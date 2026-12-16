package org.intelehealth.cms.core

/**
 * Every failure the SDK reports. Built from the server's five-field error body
 * (timestamp, status, error, message, path) or from local checks.
 *
 * The server's message is for developers only: show users [CmsMessages.forError].
 */
public sealed class CmsError {
    /** 400: the request was refused. [problems] are for developers and logs, not for users. */
    public class Validation(
        public val problems: List<FieldProblem>,
    ) : CmsError()

    /** 401: the token or session is missing or expired. The SDK signs out (principal mode). */
    public object Unauthenticated : CmsError()

    /** 403: the credential may not call this function. */
    public object Forbidden : CmsError()

    /** 404: not found, which also covers another principal's record. */
    public object NotFound : CmsError()

    /** 409: the server already has this record. */
    public class Conflict(
        public val code: String?,
    ) : CmsError()

    /** 410: the attachment is no longer available. */
    public object AttachmentGone : CmsError()

    /** 413: the attachment is too large. Checked locally first from config. */
    public object AttachmentTooLarge : CmsError()

    /** 429: too many failed attempts. No call is made until [untilEpochMillis]. */
    public class LockedOut(
        public val untilEpochMillis: Long,
    ) : CmsError()

    /** 5xx: the server failed. Retried with backoff for queued writes. */
    public class Server(
        public val status: Int,
    ) : CmsError()

    /** No connection, timeout or TLS failure. Retried with backoff for queued writes. */
    public class Network(
        public val cause: Throwable?,
    ) : CmsError()

    /** The module is not in the APK or is switched off by config. */
    public class ModuleUnavailable(
        public val module: ModuleId,
    ) : CmsError()

    /** A legal rule of the jurisdiction pack refused the input before any call was made. */
    public class PolicyViolation(
        public val reason: String,
    ) : CmsError()

    /** Any status this SDK version does not know, so older apps still handle it. */
    public class Other(
        public val status: Int,
        public val code: String?,
        public val cause: Throwable? = null,
    ) : CmsError()

    /** Worth retrying later (server or network failure). */
    public val isRetryable: Boolean get() = this is Server || this is Network

    /** Stable key for message tables and logs, e.g. "network". */
    public val key: String
        get() =
            when (this) {
                is Validation -> "validation"
                Unauthenticated -> "unauthenticated"
                Forbidden -> "forbidden"
                NotFound -> "not_found"
                is Conflict -> "conflict"
                AttachmentGone -> "attachment_gone"
                AttachmentTooLarge -> "attachment_too_large"
                is LockedOut -> "locked_out"
                is Server -> "server"
                is Network -> "network"
                is ModuleUnavailable -> "module_unavailable"
                is PolicyViolation -> "policy_violation"
                is Other -> "other"
            }

    override fun toString(): String = "CmsError($key)"
}

/** One problem from a 400 response. [field] is null when the server names none. */
public class FieldProblem(
    public val field: String?,
    public val developerMessage: String,
) {
    override fun toString(): String = "FieldProblem(${field ?: "-"}: $developerMessage)"
}
