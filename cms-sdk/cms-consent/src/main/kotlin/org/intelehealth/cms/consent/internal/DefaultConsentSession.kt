package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentReceipt
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.consent.api.SessionState
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.LanguageCode

/** Answers live in memory until [accept]; a discarded session leaves nothing behind. */
@Suppress("TooManyFunctions") // one function per ConsentSession step, plus private helpers
internal class DefaultConsentSession(
    override val id: String,
    override val route: ConsentRoute,
    override val policy: ActivePolicy,
    private val patientUuid: String,
    private val deps: CoreDependencies,
    private val module: DefaultConsentModule,
) : ConsentSession {
    override var state: SessionState = SessionState.COLLECTING
        private set
    override var language: LanguageCode? = null
        private set
    override var noticeRead: Boolean = false
        private set

    private val answers = mutableMapOf<PurposeId, Choice>()
    private val detailValues = mutableMapOf<ConsentDetail, String>()
    private var evidenceId: String? = null
    private var orderPhotoId: String? = null
    private var ageAtConsent: Int? = null

    override val choices: Map<PurposeId, Boolean>
        get() = policy.purposes.associate { it.id to (answers[it.id]?.granted ?: false) }
    override val details: Map<ConsentDetail, String> get() = detailValues.toMap()

    private val port: EvidencePort? get() = deps.capability(EvidencePort::class)
    private val isCollecting: Boolean get() = state == SessionState.COLLECTING

    private fun notCollecting(): CmsResult.Failure = refused("session is ${state.value}")

    override fun selectLanguage(language: LanguageCode): CmsResult<Unit> =
        when {
            !isCollecting -> notCollecting()
            language !in deps.config.value.allowedLanguages -> invalid("language", "$language is not allowed")
            else -> {
                if (language != this.language) noticeRead = false
                this.language = language
                ok
            }
        }

    override fun markNoticeRead(): CmsResult<Unit> =
        when {
            !isCollecting -> notCollecting()
            language == null -> invalid("language", "select the notice language first")
            else -> {
                noticeRead = true
                ok
            }
        }

    override fun detailOptions(detail: ConsentDetail): List<String> =
        DetailRules.options(detail, deps.pack.substituteConsent)

    override fun setDetail(
        detail: ConsentDetail,
        value: String,
    ): CmsResult<Unit> {
        val trimmed = value.trim()
        val allowed = route.requiredDetails + route.optionalDetails - ConsentDetail.ORDER_PHOTO
        val problem = DetailRules.problem(detail, trimmed, deps.pack.substituteConsent)
        return when {
            !isCollecting -> notCollecting()
            detail !in allowed -> refused("${detail.value} is not asked on route ${route.id}")
            trimmed.isEmpty() -> {
                // A cleared field: drop the earlier value so it is not sent.
                detailValues.remove(detail)
                ok
            }
            problem != null -> invalid(detail.value, problem)
            else -> {
                detailValues[detail] = trimmed
                ok
            }
        }
    }

    override suspend fun attachEvidence(evidenceId: String): CmsResult<Unit> {
        val gesture = EvidenceInfo.WITNESSED_GESTURE.takeIf { deps.pack.evidence.allowWitnessedGesture }
        return when {
            !isCollecting -> notCollecting()
            deps.pack.consentCapture.noticeBeforeCapture && !noticeRead -> refused("read the notice before recording")
            else -> {
                val kinds = setOfNotNull(EvidenceInfo.AUDIO, gesture)
                attach(evidenceId, kinds, this.evidenceId) { this.evidenceId = it }
            }
        }
    }

    override suspend fun attachOrderPhoto(evidenceId: String): CmsResult<Unit> =
        when {
            !isCollecting -> notCollecting()
            ConsentDetail.ORDER_PHOTO !in route.requiredDetails -> refused("route ${route.id} takes no order photo")
            else -> attach(evidenceId, setOf(EvidenceInfo.ORDER_PHOTO), orderPhotoId) { orderPhotoId = it }
        }

    override fun setChoice(
        purpose: PurposeId,
        granted: Boolean,
    ): CmsResult<Unit> =
        when {
            !isCollecting -> notCollecting()
            policy.purpose(purpose) == null -> invalid("purpose", "${purpose.value} is not in policy ${policy.version}")
            else -> {
                answers[purpose] = Choice(granted, deps.clock.nowMillis())
                ok
            }
        }

    // A second tap waits for the first, then finds the session accepted: one consent, not two.
    private val acceptLock = Mutex()

    override suspend fun accept(): CmsResult<ConsentReceipt> = acceptLock.withLock { acceptOnce() }

    private suspend fun acceptOnce(): CmsResult<ConsentReceipt> {
        if (!isCollecting) return notCollecting()
        val snapshot =
            Answers(
                route = route,
                policy = policy,
                language = language?.value,
                noticeRead = noticeRead,
                details = detailValues.toMap(),
                choices = answers.toMap(),
                evidenceId = evidenceId,
                orderPhotoId = orderPhotoId,
            )
        val today = DetailRules.isoDate(deps.clock.nowMillis())
        val result =
            AcceptRules.check(snapshot, deps.pack, today)
                ?: module.queue(id, snapshot, patientUuid, ageAtConsent)
        if (result is CmsResult.Success) state = SessionState.ACCEPTED
        return result
    }

    /** On a mismatch the session is discarded, as the workflow requires, bound or not. */
    override suspend fun checkAge(enteredAge: Int): AgeCheck {
        if (!deps.pack.consentRouting.isConsistentWithAge(route, enteredAge)) {
            return AgeCheck.Mismatch(enteredAge, route, discarded = discard() is CmsResult.Success)
        }
        ageAtConsent = enteredAge
        if (state == SessionState.ACCEPTED) module.checkAge(id, enteredAge)
        return AgeCheck.Ok
    }

    override suspend fun bindPatient(openmrsId: String): CmsResult<Int> {
        if (state != SessionState.ACCEPTED) {
            return refused("accept the consent before binding (session is ${state.value})")
        }
        val result = module.bindPatient(id, openmrsId)
        if (result is CmsResult.Success) state = SessionState.BOUND
        return result
    }

    override suspend fun discard(): CmsResult<Unit> {
        val result =
            when (state) {
                // The module refuses once the CMS has recorded the consent; bound but unsent is fine.
                SessionState.ACCEPTED, SessionState.BOUND -> module.discardSession(id)
                SessionState.COLLECTING -> {
                    listOfNotNull(evidenceId, orderPhotoId).forEach { port?.discardEvidence(it) }
                    ok
                }
                else -> ok
            }
        // A refused discard changes nothing, so the session still says what is queued.
        if (result is CmsResult.Failure) return result
        answers.clear()
        detailValues.clear()
        evidenceId = null
        orderPhotoId = null
        state = SessionState.DISCARDED
        return result
    }

    private suspend fun attach(
        id: String,
        kinds: Set<String>,
        previous: String?,
        set: (String) -> Unit,
    ): CmsResult<Unit> {
        val port = port ?: return evidenceUnavailable()
        val info = port.describeEvidence(id) ?: return invalid("evidence", "no saved evidence $id")
        if (info.kind !in kinds) return invalid("evidence", "${info.kind} cannot be used here")
        if (previous != null && previous != id) port.discardEvidence(previous)
        set(id)
        return ok
    }
}
