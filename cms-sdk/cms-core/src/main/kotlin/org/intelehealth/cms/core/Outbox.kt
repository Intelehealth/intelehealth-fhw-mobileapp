package org.intelehealth.cms.core

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** State of a queued write. */
public sealed class OutboxStatus {
    /** Waiting for a principal: captured before the patient had an id. */
    public object Parked : OutboxStatus()

    public object Pending : OutboxStatus()

    /** Sent, or no longer tracked: synced items are pruned after `sync.maxQueueAgeDays`. */
    public object Synced : OutboxStatus()

    /** Removed before it was sent: the consent was discarded or the principal's data erased. */
    public object Discarded : OutboxStatus()

    public class Failed(
        public val error: CmsError,
    ) : OutboxStatus()
}

/** Handle for a queued write; its id is sent as the Idempotency-Key header. */
public class OutboxTicket(
    public val id: String,
    public val status: OutboxStatus,
)

/**
 * For writes captured before the principal exists (assisted registration): the item
 * stays parked under [key] until bound, then [principalFields] in the body are set to
 * the principal id (e.g. user_id, child_principal_id).
 */
public class Binding(
    public val key: String,
    public val principalFields: List<String>,
)

/** Outbox totals for the host app's UI. */
public class SyncStatus(
    public val pending: Int,
    public val parked: Int,
    public val failed: Int,
    public val lastSuccessMillis: Long?,
    public val lastError: CmsError?,
) {
    internal companion object {
        val EMPTY: SyncStatus = SyncStatus(0, 0, 0, null, null)
    }
}

/** Encrypted queue for writes that matter legally. Sent in order per principal. */
@InternalCmsApi
public interface Outbox {
    /** Stores the write locally and schedules sync. Returns once it is stored. */
    public suspend fun enqueue(
        function: CmsFunction,
        body: JsonObject,
        principal: PrincipalId?,
        binding: Binding? = null,
    ): CmsResult<OutboxTicket>

    public fun observe(ticketId: String): Flow<OutboxStatus>

    /** Releases items parked under [bindingKey] for [principal]. Returns how many. */
    public suspend fun bind(
        bindingKey: String,
        principal: PrincipalId,
    ): Int

    /**
     * Discards the unsent items under [bindingKey] (parked, pending or failed): their content is
     * deleted. Returns how many. An item being sent at that moment may still go out.
     */
    public suspend fun discard(bindingKey: String): Int

    /** Binding keys starting with [prefix] that have items parked since before [createdBefore]. */
    public suspend fun parkedKeys(
        prefix: String,
        createdBefore: Long,
    ): Set<String> = emptySet()

    /**
     * Erasure: discards [principal]'s unsent items and deletes the content of every item queued
     * for them, sent or not.
     */
    public suspend fun clearPrincipal(principal: PrincipalId)
}

/** Encrypted read cache, keyed per principal so shared devices do not mix patients. */
@InternalCmsApi
public interface LocalCache {
    public suspend fun read(
        key: String,
        principal: PrincipalId?,
    ): JsonElement?

    public suspend fun write(
        key: String,
        principal: PrincipalId?,
        value: JsonElement,
    )

    public suspend fun clearPrincipal(principal: PrincipalId)

    /** Erasure: like [clearPrincipal], and later writes for [principal] are dropped until restart. */
    public suspend fun erasePrincipal(principal: PrincipalId): Unit = clearPrincipal(principal)
}
