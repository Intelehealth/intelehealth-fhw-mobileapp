package org.intelehealth.cms.core

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** State of a queued write. */
public sealed class OutboxStatus {
    /** Waiting for a principal: captured before the patient had an id. */
    public object Parked : OutboxStatus()

    public object Pending : OutboxStatus()

    public object Synced : OutboxStatus()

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

    /** Deletes items parked under [bindingKey] without a trace. Returns how many. */
    public suspend fun discard(bindingKey: String): Int

    /** Removes everything for [principal] (sign-out on a shared device, erasure). */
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
}
