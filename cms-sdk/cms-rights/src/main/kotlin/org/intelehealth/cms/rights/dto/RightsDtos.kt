package org.intelehealth.cms.rights.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B23). Unknown response
// keys are ignored; requests carry only these keys because the API refuses unknown ones.

@Serializable
internal class ErasureRequestDto(
    @SerialName("user_id") val userId: String,
    val reason: String? = null,
)

@Serializable
internal class CorrectionRequestDto(
    @SerialName("user_id") val userId: String,
    @SerialName("field_name") val fieldName: String,
    @SerialName("corrected_value") val correctedValue: String,
    val reason: String? = null,
)

@Serializable
internal class NominationRequestDto(
    @SerialName("user_id") val userId: String,
    @SerialName("nominee_name") val nomineeName: String,
    val relationship: String,
    @SerialName("nominee_contact") val nomineeContact: String? = null,
)

@Serializable
internal class RevokeNominationDto(
    @SerialName("user_id") val userId: String,
    @SerialName("nomination_id") val nominationId: String,
)

@Serializable
internal class UserOnlyDto(
    @SerialName("user_id") val userId: String,
)

@Serializable
internal class RequestResultDto(
    val id: String? = null,
    @SerialName("request_id") val requestId: String? = null,
    val status: String? = null,
)

@Serializable
internal class CorrectionDto(
    val id: String,
    @SerialName("field_name") val fieldName: String? = null,
    val status: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal class NominationDto(
    val id: String,
    @SerialName("nominee_name") val nomineeName: String? = null,
    val relationship: String? = null,
    val status: String = "",
)

@Serializable
internal class PurgeRequestDto(
    val id: String,
    val status: String = "",
    @SerialName("requested_at") val requestedAt: String? = null,
)
