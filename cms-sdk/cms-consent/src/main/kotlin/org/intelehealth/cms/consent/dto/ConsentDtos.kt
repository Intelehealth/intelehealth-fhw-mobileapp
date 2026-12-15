package org.intelehealth.cms.consent.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * record_consent body, from the Audio Consent Capture Workflow. Provisional until the
 * OpenAPI schema is published (open questions B10, B17). fiduciary_id is left out: the
 * server takes it from the credential. user_id is filled when the patient is bound.
 */
@Suppress("LongParameterList") // one parameter per field of the record_consent request
@Serializable
internal class RecordConsentRequest(
    @SerialName("consent_mechanism") val consentMechanism: String,
    @SerialName("consent_status_general") val consentStatusGeneral: String,
    @SerialName("data_point_consents") val dataPointConsents: List<DataPointConsentDto>,
    val jurisdiction: String,
    @SerialName("language_selected") val languageSelected: String,
    @SerialName("policy_id") val policyId: String,
    @SerialName("policy_version") val policyVersion: String,
    val timestamp: String,
    @SerialName("user_id") val userId: String? = null,
    /** Provisional (open question B28): who witnessed a gesture consent. Left out when null. */
    @SerialName("witness_name") val witnessName: String? = null,
)

@Serializable
internal class DataPointConsentDto(
    val id: String,
    @SerialName("purpose_id") val purposeId: String,
    @SerialName("data_point_id") val dataPointId: String? = null,
    @SerialName("purpose_agreed_to") val purposeAgreedTo: String,
    @SerialName("consent_granted") val consentGranted: Boolean,
    val status: String,
    @SerialName("timestamp_updated") val timestampUpdated: String,
)

/**
 * record_parent_consent body. Per the workflow, guardian_principal_id holds the
 * guardian's name and verification_mechanism is KYC_PROVIDER (open question B9).
 */
@Serializable
internal class RecordParentConsentRequest(
    @SerialName("guardian_principal_id") val guardianPrincipalId: String,
    @SerialName("proof_metadata") val proofMetadata: JsonObject,
    @SerialName("provider_name") val providerName: String,
    @SerialName("verification_mechanism") val verificationMechanism: String,
    @SerialName("verification_ref_id") val verificationRefId: String? = null,
    @SerialName("child_principal_id") val childPrincipalId: String? = null,
)
