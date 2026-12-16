package org.intelehealth.cms.consent.internal

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.consent.dto.DataPointConsentDto
import org.intelehealth.cms.consent.dto.RecordConsentRequest
import org.intelehealth.cms.consent.dto.RecordParentConsentRequest
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A purpose answer and the moment it was given. */
internal class Choice(
    val granted: Boolean,
    val atMillis: Long,
)

/** Everything an accepted session sends, ready for the outbox. */
@Suppress("LongParameterList") // one field per part of the two consent requests
internal class AcceptedConsent(
    val route: ConsentRoute,
    val policy: ActivePolicy,
    val language: String,
    val jurisdiction: String,
    val choices: Map<PurposeId, Choice>,
    val details: Map<ConsentDetail, String>,
    val evidenceKeys: Map<String, String>,
    val audioEvidenceId: String?,
    val orderPhotoId: String?,
    val acceptedAtMillis: Long,
    /** The evidence is a witnessed gesture, not a recording; [witnessName] saw it. */
    val witnessed: Boolean = false,
    val witnessName: String? = null,
)

/** Builds the record_consent and record_parent_consent bodies (field mapping, arch doc p.15). */
internal class ConsentPayloads(
    private val ids: IdGenerator,
) {
    fun recordConsent(consent: AcceptedConsent): RecordConsentRequest {
        val entries =
            consent.policy.purposes.map { purpose ->
                val choice = consent.choices[purpose.id]
                val granted = choice?.granted == true
                DataPointConsentDto(
                    id = ids.newId(),
                    purposeId = purpose.id.value,
                    dataPointId = purpose.dataPointId,
                    purposeAgreedTo = purpose.description ?: purpose.name,
                    consentGranted = granted,
                    status = if (granted) GRANTED else DENIED,
                    timestampUpdated = iso(choice?.atMillis ?: consent.acceptedAtMillis),
                )
            }
        // A gesture is not a spoken affirmation, whatever the route's usual mechanism is.
        val mechanism = if (consent.witnessed) WITNESSED_GESTURE else consent.route.consentMechanism
        return RecordConsentRequest(
            consentMechanism = requireNotNull(mechanism),
            consentStatusGeneral = if (entries.all { it.consentGranted }) GRANTED else PARTIAL,
            dataPointConsents = entries,
            jurisdiction = consent.jurisdiction,
            languageSelected = consent.language,
            policyId = consent.policy.policyId,
            policyVersion = consent.policy.version,
            timestamp = iso(consent.acceptedAtMillis),
            witnessName = consent.witnessName,
        )
    }

    fun recordParentConsent(consent: AcceptedConsent): RecordParentConsentRequest {
        val proof =
            buildMap<String, JsonPrimitive> {
                put("route", JsonPrimitive(consent.route.id))
                consent.details
                    .filterKeys { it !in NOT_IN_PROOF }
                    .forEach { (detail, value) -> put(detail.value.lowercase(), JsonPrimitive(value)) }
                consent.evidenceKeys[consent.audioEvidenceId]?.let { put("audio_object_key", JsonPrimitive(it)) }
                consent.evidenceKeys[consent.orderPhotoId]?.let { put("order_photo_object_key", JsonPrimitive(it)) }
                consent.witnessName?.let { put("witness_name", JsonPrimitive(it)) }
            }
        return RecordParentConsentRequest(
            guardianPrincipalId = consent.details.getValue(ConsentDetail.NAME),
            proofMetadata = JsonObject(proof),
            providerName = consent.details.getValue(ConsentDetail.VERIFIED_BY),
            verificationMechanism = KYC_PROVIDER,
        )
    }

    private companion object {
        const val GRANTED = "GRANTED"
        const val DENIED = "DENIED"
        const val PARTIAL = "PARTIAL"
        const val KYC_PROVIDER = "KYC_PROVIDER"

        /** Provisional (open question B28): the CMS value for a witnessed gesture. */
        const val WITNESSED_GESTURE = "WITNESSED_GESTURE"

        /** Sent in their own fields, or as an object key instead of an evidence id. */
        val NOT_IN_PROOF = setOf(ConsentDetail.NAME, ConsentDetail.VERIFIED_BY, ConsentDetail.ORDER_PHOTO)
    }
}

/** ISO 8601 in UTC with milliseconds, e.g. 2026-12-11T09:15:00.000Z. */
internal fun iso(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(millis))
