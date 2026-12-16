package org.intelehealth.cms.consent.internal

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.consent.api.ConsentSynced
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.OutboxHandler

/**
 * The consent calls go through the outbox as device-side steps, so the SDK sees the
 * CMS response: it keeps the consent id and tells the host app with [ConsentSynced].
 * The body is the CMS request plus [SESSION_ID], which is removed before sending.
 */
internal object ConsentSteps {
    val RECORD: CmsFunction = CmsFunction.local("consent", "record")
    val RECORD_PARENT: CmsFunction = CmsFunction.local("consent", "record_parent")
    const val SESSION_ID = "sdk_session_id"

    /** Paths inferred from the architecture doc (open question B1). */
    val RECORD_CONSENT: CmsFunction = CmsFunction("consent", "consents", "record_consent")
    val RECORD_PARENT_CONSENT: CmsFunction = CmsFunction("consent", "consents", "record_parent_consent")

    /** Response fields that may hold the new record's id (open question B18). */
    val ID_FIELDS = listOf("consent_id", "id", "parent_consent_id")
}

internal class RecordConsentHandler(
    private val deps: CoreDependencies,
    private val store: SessionStore,
    private val parent: Boolean,
) : OutboxHandler {
    override val function: CmsFunction = if (parent) ConsentSteps.RECORD_PARENT else ConsentSteps.RECORD

    override suspend fun handle(
        body: JsonObject,
        idempotencyKey: String,
    ): CmsResult<JsonElement> {
        val sessionId = body.text(ConsentSteps.SESSION_ID)
        return store.exclusive {
            // Discarded while this send waited: the CMS must not get a consent the phone forgot. Only a
            // deleted record counts; one that cannot be read still sends, as before.
            if (sessionId != null && !store.exists(sessionId)) {
                CmsResult.Failure(CmsError.PolicyViolation("consent session $sessionId was discarded"))
            } else {
                send(body, sessionId, idempotencyKey)
            }
        }
    }

    private suspend fun send(
        body: JsonObject,
        sessionId: String?,
        idempotencyKey: String,
    ): CmsResult<JsonElement> {
        val request = JsonObject(body - ConsentSteps.SESSION_ID)
        val target = if (parent) ConsentSteps.RECORD_PARENT_CONSENT else ConsentSteps.RECORD_CONSENT
        val result = deps.client.call(target, request, idempotencyKey)
        if (result is CmsResult.Success && sessionId != null) {
            // Without an id in the response, the outbox item id is the reference (B18).
            val recordId = (result.value as? JsonObject)?.firstText(ConsentSteps.ID_FIELDS) ?: idempotencyKey
            onRecorded(sessionId, recordId, request)
        }
        return result
    }

    private suspend fun onRecorded(
        sessionId: String,
        recordId: String,
        request: JsonObject,
    ) {
        val record =
            store.update(sessionId) {
                if (parent) it.parentConsentId = recordId else it.consentId = recordId
            } ?: return
        if (parent) return
        deps.events.emit(
            ConsentSynced(
                sessionId = sessionId,
                consentId = recordId,
                openmrsId = request.text("user_id") ?: record.openmrsId.orEmpty(),
                policyVersion = record.policyVersion,
                ageAtConsent = record.ageAtConsent,
                routeId = record.routeId,
            ),
        )
    }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.firstText(keys: List<String>): String? =
    keys.firstNotNullOfOrNull { key -> this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() } }
