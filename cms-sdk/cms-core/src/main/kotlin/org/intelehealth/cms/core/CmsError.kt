package org.intelehealth.cms.core

/**
 * SDK error type, built from the server's five-field error body.
 * The server's message is for developers only and never reaches end users.
 *
 * TODO(phase 3): add Validation, Unauthenticated, Forbidden, NotFound,
 * Conflict, AttachmentGone, AttachmentTooLarge, LockedOut, Server, Network.
 */
public sealed class CmsError {
    /** Any status this SDK version does not know yet, so old apps still handle it. */
    public class Other(
        public val status: Int,
        public val code: String?,
    ) : CmsError()
}
