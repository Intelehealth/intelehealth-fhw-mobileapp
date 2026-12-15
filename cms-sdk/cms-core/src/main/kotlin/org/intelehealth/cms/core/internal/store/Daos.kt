package org.intelehealth.cms.core.internal.store

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions") // one function per query
@Dao
internal interface OutboxDao {
    @Insert
    suspend fun insert(item: OutboxEntity)

    @Update
    suspend fun update(item: OutboxEntity)

    @Query("SELECT IFNULL(MAX(seq), 0) FROM outbox")
    suspend fun maxSeq(): Long

    @Query("SELECT * FROM outbox WHERE state = 'PENDING' ORDER BY seq, created_at, id")
    suspend fun pending(): List<OutboxEntity>

    /** The row as it is now, if it is still waiting to be sent (not discarded or erased meanwhile). */
    @Query("SELECT * FROM outbox WHERE id = :id AND state = 'PENDING'")
    suspend fun stillPending(id: String): OutboxEntity?

    /**
     * Records a send's outcome, only if the row is still pending: an erasure or discard made
     * during the send wins. Returns 0 when it did.
     */
    @Query(
        "UPDATE outbox SET state = :state, attempts = attempts + 1, error_key = :errorKey, " +
            "error_status = :errorStatus, updated_at = :now WHERE id = :id AND state = 'PENDING'",
    )
    suspend fun finishSend(
        id: String,
        state: String,
        errorKey: String?,
        errorStatus: Int?,
        now: Long,
    ): Int

    @Query("SELECT * FROM outbox WHERE binding_key = :key AND state = 'PARKED'")
    suspend fun parked(key: String): List<OutboxEntity>

    @Query(
        "SELECT DISTINCT binding_key FROM outbox WHERE state = 'PARKED' " +
            "AND binding_key LIKE :prefix || '%' AND created_at < :before",
    )
    suspend fun parkedKeys(
        prefix: String,
        before: Long,
    ): List<String>

    // Discarded rows are kept (blanked) so observers see Discarded, not Synced.
    @Query(
        "UPDATE outbox SET state = 'DISCARDED', body = '{}', binding_fields = NULL, updated_at = :now " +
            "WHERE binding_key = :key AND state IN ('PARKED', 'PENDING', 'FAILED')",
    )
    suspend fun discardUnsent(
        key: String,
        now: Long,
    ): Int

    /** Erasure: discards [principal]'s unsent rows and blanks the content of all their rows. */
    @Query(
        "UPDATE outbox SET " +
            "updated_at = CASE WHEN state IN ('PARKED', 'PENDING', 'FAILED') THEN :now ELSE updated_at END, " +
            "state = CASE WHEN state IN ('PARKED', 'PENDING', 'FAILED') THEN 'DISCARDED' ELSE state END, " +
            "body = '{}', binding_fields = NULL, binding_key = NULL, principal = NULL " +
            "WHERE principal = :principal",
    )
    suspend fun eraseForPrincipal(
        principal: String,
        now: Long,
    )

    @Query("DELETE FROM outbox WHERE state IN ('SYNCED', 'DISCARDED') AND updated_at < :before")
    suspend fun pruneSynced(before: Long): Int

    @Query("SELECT * FROM outbox WHERE id = :id")
    fun observe(id: String): Flow<OutboxEntity?>

    @Query("SELECT state, COUNT(*) AS count FROM outbox GROUP BY state")
    fun counts(): Flow<List<StateCount>>
}

@Dao
internal interface CacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: CacheEntity)

    @Query("SELECT * FROM cache WHERE cache_key = :key")
    suspend fun get(key: String): CacheEntity?

    @Query("DELETE FROM cache WHERE principal = :principal")
    suspend fun deleteForPrincipal(principal: String)

    @Query("DELETE FROM cache WHERE stored_at < :before")
    suspend fun deleteOlderThan(before: Long): Int
}
