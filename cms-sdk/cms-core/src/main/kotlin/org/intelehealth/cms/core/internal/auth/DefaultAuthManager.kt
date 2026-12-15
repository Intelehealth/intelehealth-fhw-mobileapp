package org.intelehealth.cms.core.internal.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.SecureStore

/**
 * Keeps the principal token in the [SecureStore] (Android Keystore by default),
 * clears it on 401 and sign-out, and tracks the 429 lockout so the SDK never
 * retries into a lock and extends it.
 */
internal class DefaultAuthManager(
    private val store: SecureStore,
    private val clock: Clock,
    private val mode: AuthMode,
    private val events: EventBus,
) : AuthManager {
    private val mutableState = MutableStateFlow(initialState())

    override val state: StateFlow<AuthState> = mutableState.asStateFlow()

    override val isGateway: Boolean = mode is AuthMode.Gateway

    override fun bearerToken(): String? = store.get(KEY_TOKEN)

    override fun onOtpSent(userId: String) {
        if (lockedUntil() == null) mutableState.value = AuthState.OtpSent(userId)
    }

    override fun onSignedIn(
        principal: PrincipalId,
        token: String,
    ) {
        store.put(KEY_TOKEN, token)
        store.put(KEY_PRINCIPAL, principal.value)
        store.put(KEY_LOCKED_UNTIL, null)
        mutableState.value = AuthState.SignedIn(principal)
    }

    override fun signOut() {
        clearSession()
        events.emit(CmsEvent.SignedOut)
    }

    override fun onUnauthenticated() {
        // Gateway mode: the host app owns the session; nothing to clear here.
        if (mode is AuthMode.Principal) signOut()
    }

    override fun onLockedOut(untilEpochMillis: Long) {
        store.put(KEY_LOCKED_UNTIL, untilEpochMillis.toString())
        mutableState.value = AuthState.LockedOut(untilEpochMillis)
        events.emit(CmsEvent.LockedOut(untilEpochMillis))
    }

    override fun lockedUntil(): Long? {
        val until = store.get(KEY_LOCKED_UNTIL)?.toLongOrNull() ?: return null
        if (until > clock.nowMillis()) return until
        store.put(KEY_LOCKED_UNTIL, null)
        if (mutableState.value is AuthState.LockedOut) mutableState.value = sessionState()
        return null
    }

    private fun clearSession() {
        store.put(KEY_TOKEN, null)
        store.put(KEY_PRINCIPAL, null)
        mutableState.value = sessionState()
    }

    private fun initialState(): AuthState {
        val until = store.get(KEY_LOCKED_UNTIL)?.toLongOrNull()
        return if (until != null && until > clock.nowMillis()) AuthState.LockedOut(until) else sessionState()
    }

    private fun sessionState(): AuthState {
        if (mode is AuthMode.Gateway) return AuthState.Delegated
        val principal = store.get(KEY_PRINCIPAL)
        return if (principal != null && store.get(KEY_TOKEN) != null) {
            AuthState.SignedIn(PrincipalId(principal))
        } else {
            AuthState.SignedOut
        }
    }

    private companion object {
        const val KEY_TOKEN = "auth.token"
        const val KEY_PRINCIPAL = "auth.principal"
        const val KEY_LOCKED_UNTIL = "auth.lockedUntil"
    }
}
