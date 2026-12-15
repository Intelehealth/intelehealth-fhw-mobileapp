package org.intelehealth.cms.core

import kotlinx.coroutines.flow.StateFlow

/** How the SDK reaches the CMS. Chosen once, at init. */
public sealed class AuthMode {
    /** The patient signs in with a one-time code; the SDK calls the CMS directly with the token. */
    public object Principal : AuthMode()

    /**
     * The SDK calls the fiduciary's own backend with the app's existing session; the
     * backend adds the API key and secret and forwards. For health-worker apps, and the
     * only way to reach functions that need an API key.
     */
    public class Gateway(
        public val baseUrl: String,
        public val sessionProvider: SessionProvider,
    ) : AuthMode()
}

/** Supplies the host app's session headers for gateway calls (e.g. its own bearer token). */
public fun interface SessionProvider {
    public suspend fun sessionHeaders(): Map<String, String>
}

/** The data principal's id as the CMS knows it (user_id, e.g. the OpenMRS patient ID). */
@JvmInline
public value class PrincipalId(
    public val value: String,
)

public sealed class AuthState {
    public object SignedOut : AuthState()

    public class OtpSent(
        public val userId: String,
    ) : AuthState()

    public class SignedIn(
        public val principal: PrincipalId,
    ) : AuthState()

    /** Too many failed attempts; the SDK makes no call until [untilEpochMillis]. */
    public class LockedOut(
        public val untilEpochMillis: Long,
    ) : AuthState()

    /** Gateway mode: the host app's session authenticates every call. */
    public object Delegated : AuthState()
}

/** Token storage, 401 handling and lockout state. Used by cms-auth and core. */
@InternalCmsApi
public interface AuthManager {
    public val state: StateFlow<AuthState>

    /** The mode chosen at init ([AuthMode.Gateway]); never changes, unlike [state]. */
    public val isGateway: Boolean

    public fun bearerToken(): String?

    public fun onOtpSent(userId: String)

    public fun onSignedIn(
        principal: PrincipalId,
        token: String,
    )

    public fun signOut()

    public fun onUnauthenticated()

    public fun onLockedOut(untilEpochMillis: Long)

    /** End of the current lockout, or null when calls are allowed. */
    public fun lockedUntil(): Long?
}
