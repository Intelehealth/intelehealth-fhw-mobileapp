package org.intelehealth.cms.core.internal.store

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.LocalCache
import org.intelehealth.cms.core.PrincipalId

internal class RoomLocalCache(
    private val dao: CacheDao,
    private val clock: Clock,
) : LocalCache {
    override suspend fun read(
        key: String,
        principal: PrincipalId?,
    ): JsonElement? {
        val entry = dao.get(cacheKey(key, principal)) ?: return null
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
        dao.put(
            CacheEntity(
                cacheKey = cacheKey(key, principal),
                principal = principal?.value,
                value = CmsJson.json.encodeToString(JsonElement.serializer(), value),
                storedAt = clock.nowMillis(),
            ),
        )
    }

    override suspend fun clearPrincipal(principal: PrincipalId) {
        dao.deleteForPrincipal(principal.value)
    }

    private fun cacheKey(
        key: String,
        principal: PrincipalId?,
    ): String = "${principal?.value.orEmpty()}|$key"
}
