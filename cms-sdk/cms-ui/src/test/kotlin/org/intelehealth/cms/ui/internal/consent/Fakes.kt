package org.intelehealth.cms.ui.internal.consent

import kotlinx.coroutines.flow.MutableStateFlow
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentReceipt
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.consent.api.SessionState
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.evidence.api.ClipPlayer
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.intelehealth.cms.jurisdiction.india.DpdpIndia

val TREATMENT = PurposeId("treatment")
val RESEARCH = PurposeId("research")

fun policy(): ActivePolicy =
    ActivePolicy(
        "policy-1",
        "3",
        listOf(
            Purpose(TREATMENT, "Treatment", null, required = true, dataPointId = null),
            Purpose(RESEARCH, "Research", null, required = false, dataPointId = null),
        ),
    )

internal class FakeServices : ConsentServices {
    var policyResult: CmsResult<ActivePolicy> = CmsResult.Success(policy())
    val texts = mutableMapOf("consent.notice.en" to "Notice", "consent.script.ADULT.en" to "Script A")
    val sessions = mutableListOf<FakeSession>()
    val discardedEvidence = mutableListOf<String>()
    var nextClip = StoppedClip(ClipStatus.READY, 16_000, "clip-1")
    var recorder: FakeRecorder? = null

    override val languages: List<LanguageCode> = listOf(LanguageCode("en"), LanguageCode("hi"))
    override val minClipSeconds: Int = 15

    override fun text(
        key: String,
        language: LanguageCode,
    ): String? = texts["$key.${language.value}"]

    override fun message(
        error: CmsError,
        language: LanguageCode?,
    ): String = "error:${error.key}"

    override suspend fun activePolicy(): CmsResult<ActivePolicy> = policyResult

    /** Choice details every new session offers. */
    var detailOptions: Map<ConsentDetail, List<String>> = emptyMap()

    override fun startSession(
        preScreen: PreScreen,
        policy: ActivePolicy,
        patientUuid: String,
    ): ConsentSession {
        val route = DpdpIndia.consentRouting.route(preScreen)
        return FakeSession("session-${sessions.size + 1}", route, policy).also {
            it.options = detailOptions
            sessions += it
        }
    }

    override fun newRecorder(): ClipRecorder = FakeRecorder(nextClip).also { recorder = it }

    override suspend fun savePhoto(jpeg: ByteArray): CmsResult<String> = CmsResult.Success("photo-1")

    override suspend fun witnessedGesture(witnessName: String): CmsResult<String> =
        CmsResult.Success("gesture-$witnessName")

    override suspend fun player(evidenceId: String): CmsResult<ClipPlayer> = CmsResult.Failure(CmsError.NotFound)

    override suspend fun discardEvidence(evidenceId: String) {
        discardedEvidence += evidenceId
    }
}

internal class FakeRecorder(
    private val clip: StoppedClip,
) : ClipRecorder {
    override val elapsedMillis = MutableStateFlow(0L)
    override val level = MutableStateFlow(0f)
    var cancelled = false

    override fun start(): CmsResult<Unit> = CmsResult.Success(Unit)

    override suspend fun stop(): CmsResult<StoppedClip> = CmsResult.Success(clip)

    override fun cancel() {
        cancelled = true
    }
}

/** Records what the flow asked of the session; checks only what the flow relies on. */
class FakeSession(
    override val id: String,
    override val route: ConsentRoute,
    override val policy: ActivePolicy,
) : ConsentSession {
    override var state: SessionState = SessionState.COLLECTING
    override var language: LanguageCode? = null
    override var noticeRead: Boolean = false
    override val details = mutableMapOf<ConsentDetail, String>()
    val granted = mutableMapOf<PurposeId, Boolean>()
    var evidence: String? = null
    var orderPhoto: String? = null
    var invalidDetail: ConsentDetail? = null

    override val choices: Map<PurposeId, Boolean>
        get() = policy.purposes.associate { it.id to (granted[it.id] ?: false) }

    override fun selectLanguage(language: LanguageCode): CmsResult<Unit> {
        this.language = language
        return CmsResult.Success(Unit)
    }

    override fun markNoticeRead(): CmsResult<Unit> {
        noticeRead = true
        return CmsResult.Success(Unit)
    }

    var options: Map<ConsentDetail, List<String>> = emptyMap()

    override fun detailOptions(detail: ConsentDetail): List<String> = options[detail].orEmpty()

    override fun setDetail(
        detail: ConsentDetail,
        value: String,
    ): CmsResult<Unit> {
        if (detail == invalidDetail) return CmsResult.Failure(CmsError.Validation(emptyList()))
        details[detail] = value
        return CmsResult.Success(Unit)
    }

    override suspend fun attachEvidence(evidenceId: String): CmsResult<Unit> {
        evidence = evidenceId
        return CmsResult.Success(Unit)
    }

    override suspend fun attachOrderPhoto(evidenceId: String): CmsResult<Unit> {
        orderPhoto = evidenceId
        return CmsResult.Success(Unit)
    }

    override fun setChoice(
        purpose: PurposeId,
        granted: Boolean,
    ): CmsResult<Unit> {
        this.granted[purpose] = granted
        return CmsResult.Success(Unit)
    }

    override suspend fun accept(): CmsResult<ConsentReceipt> {
        state = SessionState.ACCEPTED
        return CmsResult.Success(receipt(id))
    }

    override suspend fun checkAge(enteredAge: Int): AgeCheck = AgeCheck.Ok

    override suspend fun bindPatient(openmrsId: String): CmsResult<Int> = CmsResult.Success(0)

    override suspend fun discard(): CmsResult<Unit> {
        state = SessionState.DISCARDED
        return CmsResult.Success(Unit)
    }
}

/** ConsentReceipt has an internal constructor; reflection stands in for cms-consent. */
private fun receipt(sessionId: String): ConsentReceipt =
    ConsentReceipt::class.java.declaredConstructors
        .first { it.parameterCount == 3 }
        .newInstance(sessionId, 0L, emptyMap<String, String>()) as ConsentReceipt
