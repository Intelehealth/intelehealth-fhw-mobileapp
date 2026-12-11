package org.intelehealth.cms.auth.internal

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.auth.api.AuthModule
import org.intelehealth.cms.auth.dto.LoginRequestDto
import org.intelehealth.cms.auth.dto.LoginResponseDto
import org.intelehealth.cms.auth.dto.OtpRequestDto
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.callTyped

internal class DefaultAuthModule(
    private val deps: CoreDependencies,
) : AuthModule {
    override val id: ModuleId = ModuleId.AUTH

    override val state: StateFlow<AuthState> get() = deps.auth.state

    override suspend fun requestOtp(userId: String): CmsResult<Unit> {
        if (isGateway) return gatewayRefusal()
        if (userId.isBlank()) return invalid("user id is required")
        val body = OtpRequestDto(userId.trim(), deps.fiduciaryId)
        return when (val result = deps.client.callTyped<OtpRequestDto, JsonElement>(REQUEST_OTP, body)) {
            is CmsResult.Failure -> result
            is CmsResult.Success -> {
                deps.auth.onOtpSent(userId.trim())
                CmsResult.Success(Unit)
            }
        }
    }

    override suspend fun login(
        userId: String,
        otp: String,
    ): CmsResult<PrincipalId> {
        if (isGateway) return gatewayRefusal()
        if (userId.isBlank()) return invalid("user id is required")
        if (!OTP.matches(otp.trim())) return invalid("the code is 4 to 8 digits")
        val body = LoginRequestDto(userId.trim(), deps.fiduciaryId, otp.trim())
        return when (val result = deps.client.callTyped<LoginRequestDto, LoginResponseDto>(LOGIN, body)) {
            is CmsResult.Failure -> result
            is CmsResult.Success -> signedIn(result.value, userId.trim())
        }
    }

    override fun signOut() {
        if (!isGateway) deps.auth.signOut()
    }

    private fun signedIn(
        response: LoginResponseDto,
        userId: String,
    ): CmsResult<PrincipalId> {
        val token = response.token ?: response.accessToken
        if (token.isNullOrBlank()) return CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))
        val principal = PrincipalId(response.userId ?: userId)
        deps.auth.onSignedIn(principal, token)
        return CmsResult.Success(principal)
    }

    private val isGateway: Boolean get() = deps.auth.state.value is AuthState.Delegated

    private fun gatewayRefusal(): CmsResult.Failure = CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId.AUTH))

    private fun invalid(reason: String): CmsResult.Failure = CmsResult.Failure(CmsError.PolicyViolation(reason))

    companion object {
        /** Public functions: no credential needed (paths inferred, open question B1). */
        val REQUEST_OTP = CmsFunction("public", "auth", "request_principal_otp")
        val LOGIN = CmsFunction("public", "auth", "principal_login")

        private val OTP = Regex("\\d{4,8}")
        private const val HTTP_OK = 200
    }
}
