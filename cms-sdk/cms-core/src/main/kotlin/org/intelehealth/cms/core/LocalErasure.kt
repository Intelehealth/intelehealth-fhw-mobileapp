package org.intelehealth.cms.core

/**
 * After the CMS accepts an erasure: deletes everything the SDK holds for [principal] on the
 * phone (cached reads, queued writes, each module's vault files and, when it is the signed-in
 * principal, the session token) and emits [CmsEvent.PrincipalDataErased]
 * (architecture doc, "Erasure on device").
 */
@InternalCmsApi
public suspend fun CoreDependencies.erasePrincipalLocally(
    principal: PrincipalId,
    requestId: String,
) {
    cache.erasePrincipal(principal)
    outbox.clearPrincipal(principal)
    eraseModuleData(principal)
    val state = auth.state.value
    if (state is AuthState.SignedIn && state.principal == principal) auth.signOut()
    events.emit(CmsEvent.PrincipalDataErased(principal, requestId))
}
