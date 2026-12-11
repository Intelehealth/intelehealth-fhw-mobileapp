package org.intelehealth.cms.auth.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B25).

@Serializable
internal class OtpRequestDto(
    @SerialName("user_id") val userId: String,
    @SerialName("fiduciary_id") val fiduciaryId: String,
)

@Serializable
internal class LoginRequestDto(
    @SerialName("user_id") val userId: String,
    @SerialName("fiduciary_id") val fiduciaryId: String,
    val otp: String,
)

@Serializable
internal class LoginResponseDto(
    val token: String? = null,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("user_id") val userId: String? = null,
)
