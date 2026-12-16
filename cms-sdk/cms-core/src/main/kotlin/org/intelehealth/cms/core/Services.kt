package org.intelehealth.cms.core

/**
 * Swappable services. Each has a default; replace one in the init builder's
 * `services { }` block or in tests.
 */
public interface HttpEngine {
    public suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResponse

    public suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse

    /** Byte upload, e.g. a PUT to a pre-signed S3 URL. Engines that cannot upload refuse. */
    public suspend fun put(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): HttpResponse = throw UnsupportedOperationException("This HttpEngine does not support PUT")
}

/** An HTTP response. Header names are lower-case. */
public class HttpResponse(
    public val status: Int,
    public val headers: Map<String, String>,
    public val body: String,
)

/** Small encrypted key-value store for tokens and keys. Default: Android Keystore. */
public interface SecureStore {
    /** The value, or null when there is none or it cannot be read (e.g. its key is gone). */
    public fun get(key: String): String?

    /** True when a value is stored for [key], readable or not. */
    public fun contains(key: String): Boolean = get(key) != null

    /** Stores [value], or removes the key when [value] is null. */
    public fun put(
        key: String,
        value: String?,
    )
}

public fun interface Clock {
    public fun nowMillis(): Long
}

public fun interface IdGenerator {
    public fun newId(): String
}

/** Runs the offline outbox. Default: WorkManager with a network constraint. */
public interface Scheduler {
    /**
     * [immediate] true: sync now, skipping any retry wait (the host asked, or a principal signed in).
     * False: make sure a sync is queued, without disturbing one already waiting or running.
     */
    public fun scheduleSync(immediate: Boolean)

    public fun cancelSync()
}

/** Receives the SDK's PII-free event log (function, status, latency). Default: discard. */
public fun interface AuditSink {
    public fun record(event: AuditEvent)
}

/** One audited call. Never contains user ids, tokens or request or response bodies. */
public class AuditEvent(
    public val function: String,
    public val status: Int?,
    public val outcome: String,
    public val latencyMillis: Long,
    public val atMillis: Long,
) {
    override fun toString(): String = "AuditEvent($function, $status, $outcome, ${latencyMillis}ms)"
}
