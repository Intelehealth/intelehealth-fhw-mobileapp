package org.intelehealth.cms.core

/**
 * Marks API meant only for the SDK's own feature modules (function client, outbox,
 * cache, auth state). Host apps must not use it; it can change in any release.
 * SDK modules opt in through the build's convention plugin.
 */
@RequiresOptIn(
    message = "SDK-internal API for CMS feature modules. Host apps must not use it.",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY,
    AnnotationTarget.CONSTRUCTOR,
    AnnotationTarget.TYPEALIAS,
)
public annotation class InternalCmsApi
