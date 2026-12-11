package org.intelehealth.cms.auth.api

import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId

/**
 * One-time-code sign-in for patient-facing apps (AuthMode.Principal). The token is kept with
 * an Android Keystore key and cleared on 401 or sign-out. Repeated wrong codes lock the
 * principal out (429): [state] becomes LockedOut and no call is made until the lock ends.
 *
 * In gateway mode the host app owns the session, so every call returns ModuleUnavailable.
 *
 * ```
 * auth.requestOtp("10045-6")            // state: OtpSent
 * auth.login("10045-6", "482913")       // state: SignedIn
 * ```
 */
public interface AuthModule : CmsModule {
    public val state: StateFlow<AuthState>

    /** Sends a one-time code to the principal's registered contact. */
    public suspend fun requestOtp(userId: String): CmsResult<Unit>

    /** Signs in with the code; the principal is then used for every call. */
    public suspend fun login(
        userId: String,
        otp: String,
    ): CmsResult<PrincipalId>

    /** Forgets the token on this phone. */
    public fun signOut()
}
