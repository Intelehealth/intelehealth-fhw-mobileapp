package org.intelehealth.cms.core.internal.store

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.LocalCache
import org.intelehealth.cms.core.PrincipalId
import java.util.concurrent.ConcurrentHashMap

/**
 * Encrypted read cache. Entries older than [maxAgeDays] (the pack's RetentionPolicy; null = no
 * limit) are treated as missing and deleted (architecture doc: cached records expire per
 * RetentionPolicy).
 */
internal class RoomLocalCache(
    private val daoProvider: suspend () -> CacheDao,
    private val clock: Clock,
    private val maxAgeDays: Int? = null,
) : LocalCache {
    constructor(dao: CacheDao, clock: Clock, maxAgeDays: Int? = null) : this({ dao }, clock, maxAgeDays)

    private suspend fun dao(): CacheDao = daoProvider()

    // Principals erased in this process: a read still in flight must not cache their data again.
    // Kept until the app restarts.
    private val erased: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun read(
        key: String,
        principal: PrincipalId?,
    ): JsonElement? {
        val entry = dao().get(cacheKey(key, principal)) ?: return null
        val cutoff = expiryCutoff(clock.nowMillis(), maxAgeDays)
        if (cutoff != null && entry.storedAt < cutoff) {
            dao().deleteOlderThan(cutoff)
            return null
        }
        return try {
            CmsJson.json.parseToJsonElement(entry.value)
        } catch (_: SerializationException) {
            null
        }
    }

    override suspend fun write(
        key: String,
        principal: PrincipalId?,
        value: JsonElement,
    ) {
        if (principal != null && principal.value in erased) return
        dao().put(
            CacheEntity(
                cacheKey = cacheKey(key, principal),
                principal = principal?.value,
                value = CmsJson.json.encodeToString(JsonElement.serializer(), value),
                storedAt = clock.nowMillis(),
            ),
        )
    }

    override suspend fun clearPrincipal(principal: PrincipalId) {
        dao().deleteForPrincipal(principal.value)
    }

    override suspend fun erasePrincipal(principal: PrincipalId) {
        erased += principal.value
        dao().deleteForPrincipal(principal.value)
    }

    private fun cacheKey(
        key: String,
        principal: PrincipalId?,
    ): String = "${principal?.value.orEmpty()}|$key"
}

/** Entries stored before the returned time have expired; null when there is no limit. */
internal fun expiryCutoff(
    nowMillis: Long,
    maxAgeDays: Int?,
): Long? = maxAgeDays?.let { nowMillis - it * MILLIS_PER_DAY }

private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
