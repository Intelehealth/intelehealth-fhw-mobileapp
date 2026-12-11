package org.intelehealth.cms.wallet.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B24).

@Serializable
internal class WalletConsentDto(
    @SerialName("purpose_id") val purposeId: String,
    val status: String = "",
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
internal class WalletPurposeDto(
    @SerialName("purpose_id") val purposeId: String,
    val name: String = "",
    val description: String? = null,
    val required: Boolean = false,
    @SerialName("data_point_id") val dataPointId: String? = null,
)
