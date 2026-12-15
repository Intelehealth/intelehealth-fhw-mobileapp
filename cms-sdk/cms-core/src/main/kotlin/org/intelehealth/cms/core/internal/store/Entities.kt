package org.intelehealth.cms.core.internal.store

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

internal object OutboxState {
    const val PARKED = "PARKED"
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"

    /** Removed before it was sent (erasure or a discarded consent); the body is blanked. */
    const val DISCARDED = "DISCARDED"
}

/** A queued write. [id] doubles as the Idempotency-Key header. Items go out in [seq] order:
 * a counter, because several items are often queued in the same millisecond. */
@Entity(
    tableName = "outbox",
    indices = [Index("principal"), Index("binding_key"), Index("state", "created_at")],
)
@Suppress("LongParameterList") // one parameter per table column
internal class OutboxEntity(
    @PrimaryKey val id: String,
    val category: String,
    val service: String,
    val name: String,
    val body: String,
    val principal: String?,
    @ColumnInfo(name = "binding_key") val bindingKey: String?,
    @ColumnInfo(name = "binding_fields") val bindingFields: String?,
    val state: String,
    val attempts: Int,
    @ColumnInfo(name = "error_key") val errorKey: String?,
    @ColumnInfo(name = "error_status") val errorStatus: Int?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val seq: Long = 0,
) {
    @Suppress("LongParameterList")
    fun copy(
        body: String = this.body,
        principal: String? = this.principal,
        bindingKey: String? = this.bindingKey,
        bindingFields: String? = this.bindingFields,
        state: String = this.state,
        attempts: Int = this.attempts,
        errorKey: String? = this.errorKey,
        errorStatus: Int? = this.errorStatus,
        updatedAt: Long = this.updatedAt,
    ): OutboxEntity =
        OutboxEntity(
            id,
            category,
            service,
            name,
            body,
            principal,
            bindingKey,
            bindingFields,
            state,
            attempts,
            errorKey,
            errorStatus,
            createdAt,
            updatedAt,
            seq,
        )
}

/** A cached read, keyed per principal so shared devices never mix patients. */
@Entity(tableName = "cache", indices = [Index("principal")])
internal class CacheEntity(
    @PrimaryKey @ColumnInfo(name = "cache_key") val cacheKey: String,
    val principal: String?,
    val value: String,
    @ColumnInfo(name = "stored_at") val storedAt: Long,
)

internal class StateCount(
    val state: String,
    val count: Int,
)
