package org.intelehealth.cms.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * A list read, cache first then refreshed (architecture doc, "Offline outbox": reads serve
 * the cache first and refresh in the background).
 *
 * Emits the cached copy when there is one, then the fresh one. A refresh that fails for a
 * retryable reason (offline, server error) is not emitted when the cache was; any other
 * failure is. [decode] returns null for a response it cannot read.
 */
@InternalCmsApi
public fun <T> CoreDependencies.cacheThenRefresh(
    cacheKey: String,
    principal: PrincipalId?,
    function: CmsFunction,
    body: JsonElement,
    decode: (JsonElement) -> T?,
): Flow<CmsResult<T>> =
    flow {
        val cached = cache.read(cacheKey, principal)?.let(decode)
        if (cached != null) emit(CmsResult.Success(cached))
        when (val fresh = client.call(function, body)) {
            is CmsResult.Success -> {
                val value = decode(fresh.value)
                if (value == null) {
                    emit(CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE)))
                } else {
                    cache.write(cacheKey, principal, fresh.value)
                    emit(CmsResult.Success(value))
                }
            }
            is CmsResult.Failure -> if (cached == null || !fresh.error.isRetryable) emit(fresh)
        }
    }

/** ISO 8601 in UTC with milliseconds, the form the CMS takes for timestamps. */
@InternalCmsApi
public fun isoUtc(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(millis))

/**
 * The list in a response: the response itself when it is an array, else the first array
 * found under one of [keys] (list responses are not fixed yet, open question B23).
 */
@InternalCmsApi
public fun JsonElement.listItems(keys: List<String> = LIST_KEYS): JsonArray? =
    this as? JsonArray ?: (this as? JsonObject)?.let { obj -> keys.firstNotNullOfOrNull { obj[it] as? JsonArray } }

private val LIST_KEYS = listOf("items", "data", "results")
