package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.consent.api.ConsentReceipt
import org.intelehealth.cms.consent.api.ConsentSession
import org.intelehealth.cms.consent.api.ConsentSynced
import org.intelehealth.cms.consent.api.ConsentWithdrawal
import org.intelehealth.cms.consent.api.ReconsentReason
import org.intelehealth.cms.consent.dto.RecordConsentRequest
import org.intelehealth.cms.consent.dto.RecordParentConsentRequest
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.jurisdiction.PreScreen

@Suppress("TooManyFunctions") // one override per ConsentModule and CmsModule function, plus helpers
internal class DefaultConsentModule(
    private val deps: CoreDependencies,
    private val store: SessionStore = SessionStore(deps.vault),
) : ConsentModule,
    ConsentWithdrawal by Withdrawals(deps) {
    override val id: ModuleId = ModuleId.CONSENT

    private val payloads = ConsentPayloads(deps.ids)
    private val port: EvidencePort? get() = deps.capability(EvidencePort::class)

    override fun startAssistedSession(
        preScreen: PreScreen,
        policy: ActivePolicy,
        patientUuid: String,
    ): ConsentSession {
        val route = deps.pack.consentRouting.route(preScreen)
        return DefaultConsentSession(deps.ids.newId(), route, policy, patientUuid, deps, this)
    }

    override suspend fun bindPatient(
        sessionId: String,
        openmrsId: String,
    ): CmsResult<Int> {
        if (!isValidOpenmrsId(openmrsId)) return invalid("openmrs_id", "1 to 64 letters, digits or hyphens")
        val record = store.get(sessionId) ?: return refused("no accepted session $sessionId")
        // The same id again is a retry; another id would move a recorded consent to a different patient.
        if (record.openmrsId != null && record.openmrsId != openmrsId) return refused("bound to another patient")
        store.update(sessionId) { it.openmrsId = openmrsId }
        return CmsResult.Success(deps.outbox.bind(record.bindingKey, PrincipalId(openmrsId)))
    }

    override suspend fun discardSession(sessionId: String): CmsResult<Unit> = store.exclusive { discardNow(sessionId) }

    private suspend fun discardNow(sessionId: String): CmsResult<Unit> {
        val record = store.get(sessionId) ?: return ok
        // Bound but unrecorded is allowed: e.g. its audio upload failed and the consent can never go out.
        if (record.consentId != null) return refused("consent was already recorded; use withdrawal instead")
        deps.outbox.discard(record.bindingKey)
        record.evidenceIds.forEach { port?.discardEvidence(it) }
        store.delete(record)
        return ok
    }

    override suspend fun checkAge(
        sessionId: String,
        enteredAge: Int,
    ): CmsResult<AgeCheck> {
        val record = store.get(sessionId) ?: return refused("no accepted session $sessionId")
        val route =
            deps.pack.consentRouting.routes
                .firstOrNull { it.id == record.routeId }
                ?: return refused("unknown route ${record.routeId}")
        if (!deps.pack.consentRouting.isConsistentWithAge(route, enteredAge)) {
            val discarded = discardSession(sessionId) is CmsResult.Success
            return CmsResult.Success(AgeCheck.Mismatch(enteredAge, route, discarded))
        }
        store.update(sessionId) { it.ageAtConsent = enteredAge }
        return CmsResult.Success(AgeCheck.Ok)
    }

    override suspend fun confirmLinked(consentId: String): CmsResult<Unit> {
        val record =
            store.sessionFor(consentId)?.let { store.get(it) }
                ?: return refused("unknown consent $consentId")
        val port = port ?: return evidenceUnavailable()
        val failure =
            record.evidenceIds
                .map { port.confirmEvidenceLinked(it) }
                .firstOrNull { it is CmsResult.Failure }
        if (failure != null) return failure
        store.delete(record)
        return ok
    }

    override suspend fun unlinkedConsents(): List<ConsentSynced> =
        store.all().mapNotNull { record ->
            val consentId = record.consentId ?: return@mapNotNull null
            val openmrsId = record.openmrsId ?: return@mapNotNull null
            ConsentSynced(
                sessionId = record.sessionId,
                consentId = consentId,
                openmrsId = openmrsId,
                policyVersion = record.policyVersion,
                ageAtConsent = record.ageAtConsent,
                routeId = record.routeId,
            )
        }

    /** Erasure: drops the patient's session records and deletes their evidence from the phone. */
    override suspend fun onPrincipalErased(principal: PrincipalId) {
        store.all().filter { it.openmrsId == principal.value }.forEach { record ->
            // Evidence may be switched off by config now and still hold this patient's files.
            record.evidenceIds.forEach { deps.installedCapability(EvidencePort::class)?.discardEvidence(it) }
            store.delete(record)
        }
    }

    /**
     * Removes what an interrupted consent left behind, at least a day old so a consent in progress is
     * never touched: evidence that no accepted session uses and was never queued, and parked items
     * whose session record was never saved (the app stopped inside [queue]).
     */
    override suspend fun cleanUp() {
        val before = deps.clock.nowMillis() - LEFTOVER_AGE_MILLIS
        val records = store.all()
        val used = records.flatMap { it.evidenceIds }.toSet()
        port?.let { evidence ->
            evidence.unqueuedEvidence(before).filterNot { it in used }.forEach { evidence.discardEvidence(it) }
        }
        val sessions = records.map { it.bindingKey }.toSet()
        deps.outbox
            .parkedKeys(SessionRecord.bindingKey(""), before)
            .filterNot { it in sessions }
            .forEach { deps.outbox.discard(it) }
    }

    override fun reconsentNeeded(
        policyVersionAtConsent: String,
        latestPolicyVersion: String,
        ageAtConsent: Int,
        ageNow: Int,
    ): ReconsentReason? {
        val capture = deps.pack.consentCapture
        val majority = deps.pack.substituteConsent.ageOfMajority
        val onPolicy = capture.reconsentOnPolicyChange || deps.config.value.reconsentOnPolicyChange
        return when {
            onPolicy && policyVersionAtConsent != latestPolicyVersion -> ReconsentReason.POLICY_CHANGED
            capture.reconsentOnReachingMajority && ageAtConsent < majority && ageNow >= majority ->
                ReconsentReason.REACHED_MAJORITY
            else -> null
        }
    }

    /** Queues the uploads, then the consent records, all parked under one binding. */
    internal suspend fun queue(
        sessionId: String,
        answers: Answers,
        patientUuid: String,
        ageAtConsent: Int?,
    ): CmsResult<ConsentReceipt> {
        val bindingKey = SessionRecord.bindingKey(sessionId)
        val evidence = listOfNotNull(answers.evidenceId, answers.orderPhotoId)
        val keys = mutableMapOf<String, String>()
        val failure =
            queueEvidence(evidence, patientUuid, bindingKey, keys)
                ?: deps.queueRecords(
                    payloads,
                    sessionId,
                    bindingKey,
                    deps.acceptedConsent(answers, keys, gesture(answers)),
                )
        if (failure != null) {
            // Undo what was queued. If the database cannot be opened, nothing was queued and the
            // failure is returned as it is, not replaced by a crash.
            try {
                deps.outbox.discard(bindingKey)
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") ignored: RuntimeException,
            ) {
                // Nothing was queued, so there is nothing to undo.
            }
            return failure
        }
        val now = deps.clock.nowMillis()
        val policyVersion = answers.policy.version
        store.save(SessionRecord(sessionId, answers.route.id, policyVersion, evidence, now, ageAtConsent))
        return CmsResult.Success(ConsentReceipt(sessionId, now, keys.toMap()))
    }

    /** The session's evidence when it is a witnessed gesture, with the witness's name. */
    private suspend fun gesture(answers: Answers): EvidenceInfo? =
        answers.evidenceId
            ?.let { port?.describeEvidence(it) }
            ?.takeIf { it.kind == EvidenceInfo.WITNESSED_GESTURE }

    /** Uploads go first, so their object keys can go into the consent records. */
    private suspend fun queueEvidence(
        evidence: List<String>,
        patientUuid: String,
        bindingKey: String,
        keys: MutableMap<String, String>,
    ): CmsResult.Failure? {
        if (evidence.isEmpty()) return null
        val port = port ?: return evidenceUnavailable()
        val binding = Binding(bindingKey, emptyList())
        for (id in evidence) {
            // A witnessed gesture is a record, not a file: nothing to upload.
            if (port.describeEvidence(id)?.hasFile == false) continue
            when (val key = port.queueEvidenceUpload(id, patientUuid, null, binding)) {
                is CmsResult.Failure -> return key
                is CmsResult.Success -> keys[id] = key.value
            }
        }
        return null
    }
}

private const val LEFTOVER_AGE_MILLIS = 24L * 60 * 60 * 1000
private val CONSENT_FIELDS = listOf("user_id")
private val PARENT_FIELDS = listOf("child_principal_id")

/** record_parent_consent first on guardian routes, so it is in the CMS before the child's consent. */
private suspend fun CoreDependencies.queueRecords(
    payloads: ConsentPayloads,
    sessionId: String,
    bindingKey: String,
    consent: AcceptedConsent,
): CmsResult.Failure? {
    if (consent.route.recordsGuardianConsent) {
        val request = payloads.recordParentConsent(consent)
        val json = CmsJson.json.encodeToJsonElement(RecordParentConsentRequest.serializer(), request)
        val binding = Binding(bindingKey, PARENT_FIELDS)
        enqueue(ConsentSteps.RECORD_PARENT, sessionId, json.jsonObject, binding)?.let { return it }
    }
    val request = payloads.recordConsent(consent)
    val json = CmsJson.json.encodeToJsonElement(RecordConsentRequest.serializer(), request)
    return enqueue(ConsentSteps.RECORD, sessionId, json.jsonObject, Binding(bindingKey, CONSENT_FIELDS))
}

/** Queues a consent step, parked under [binding], with the session id the handler needs. */
private suspend fun CoreDependencies.enqueue(
    step: CmsFunction,
    sessionId: String,
    request: JsonObject,
    binding: Binding,
): CmsResult.Failure? {
    val body = JsonObject(request + (ConsentSteps.SESSION_ID to JsonPrimitive(sessionId)))
    return outbox.enqueue(step, body, principal = null, binding = binding) as? CmsResult.Failure
}

private fun CoreDependencies.acceptedConsent(
    answers: Answers,
    keys: Map<String, String>,
    gesture: EvidenceInfo?,
) = AcceptedConsent(
    route = answers.route,
    policy = answers.policy,
    language = requireNotNull(answers.language),
    jurisdiction = pack.apiJurisdiction,
    choices = answers.choices,
    details = answers.details,
    evidenceKeys = keys,
    audioEvidenceId = answers.evidenceId,
    orderPhotoId = answers.orderPhotoId,
    acceptedAtMillis = clock.nowMillis(),
    witnessed = gesture != null,
    witnessName = gesture?.witnessName,
)
