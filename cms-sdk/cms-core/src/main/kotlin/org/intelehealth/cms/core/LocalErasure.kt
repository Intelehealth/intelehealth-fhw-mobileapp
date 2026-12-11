package org.intelehealth.cms.core

/**
 * After the CMS accepts an erasure: deletes everything the SDK holds for [principal] on the
 * phone (cached reads and queued writes) and emits [CmsEvent.PrincipalDataErased]
 * (architecture doc, "Erasure on device").
 */
@InternalCmsApi
public suspend fun CoreDependencies.erasePrincipalLocally(
    principal: PrincipalId,
    requestId: String,
) {
    cache.clearPrincipal(principal)
    outbox.clearPrincipal(principal)
    events.emit(CmsEvent.PrincipalDataErased(principal, requestId))
}
