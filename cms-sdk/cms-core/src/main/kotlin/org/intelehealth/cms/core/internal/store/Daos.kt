package org.intelehealth.cms.core.internal.store

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
internal interface OutboxDao {
    @Insert
    suspend fun insert(item: OutboxEntity)

    @Update
    suspend fun update(item: OutboxEntity)

    @Query("SELECT * FROM outbox WHERE state = 'PENDING' ORDER BY created_at, id")
    suspend fun pending(): List<OutboxEntity>

    @Query("SELECT * FROM outbox WHERE binding_key = :key AND state = 'PARKED'")
    suspend fun parked(key: String): List<OutboxEntity>

    @Query("DELETE FROM outbox WHERE binding_key = :key AND state = 'PARKED'")
    suspend fun deleteParked(key: String): Int

    @Query("DELETE FROM outbox WHERE principal = :principal")
    suspend fun deleteForPrincipal(principal: String)

    @Query("DELETE FROM outbox WHERE state = 'SYNCED' AND updated_at < :before")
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
