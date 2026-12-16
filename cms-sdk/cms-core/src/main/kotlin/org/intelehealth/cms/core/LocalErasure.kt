package org.intelehealth.cms.core

/**
 * After the CMS accepts an erasure: deletes everything the SDK holds for [principal] on the
 * phone. Nothing is sent first: the caller sent the patient's queue up to their last withdrawal
 * before the erasure request ([CoreDependencies.sendWithdrawals]), and anything still queued for them
 * (consents, audio uploads, wallet grants) is discarded, so it never recreates their data on the
 * server. Then it deletes the cached reads, queued writes, each module's vault files and, when it
 * is the signed-in principal, the session token, and emits [CmsEvent.PrincipalDataErased]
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
