package org.intelehealth.cms.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** One IntegratorAPI function: POST /api/v1/{category}/{service}/{func}. */
public class CmsFunction(
    public val category: String,
    public val service: String,
    public val name: String,
) {
    public val path: String get() = "/api/v1/$category/$service/$name"

    /** Public functions need no credential (e.g. OTP request, directory). */
    public val isPublic: Boolean get() = category == PUBLIC_CATEGORY

    /** Handled on the device by a module's [OutboxHandler], never sent to the CMS. */
    public val isLocal: Boolean get() = category == LOCAL_CATEGORY

    override fun equals(other: Any?): Boolean = other is CmsFunction && other.path == path

    override fun hashCode(): Int = path.hashCode()

    override fun toString(): String = path

    public companion object {
        private const val PUBLIC_CATEGORY = "public"
        private const val LOCAL_CATEGORY = "sdk"

        /** A device-side step queued in the outbox, e.g. an evidence upload. */
        public fun local(
            service: String,
            name: String,
        ): CmsFunction = CmsFunction(LOCAL_CATEGORY, service, name)
    }
}

/** A call on its way through the interceptor chain. */
public class CallRequest(
    public val function: CmsFunction,
    public val body: JsonElement,
    public val headers: Map<String, String> = emptyMap(),
    public val idempotencyKey: String? = null,
) {
    public fun withHeader(
        name: String,
        value: String,
    ): CallRequest = CallRequest(function, body, headers + (name to value), idempotencyKey)
}

/**
 * Cross-cutting behaviour (tracing, metrics, extra headers, test faults) without
 * touching module code. Added in the init builder.
 */
public fun interface CallInterceptor {
    public suspend fun intercept(chain: CallChain): CmsResult<JsonElement>
}

public interface CallChain {
    public val request: CallRequest

    public suspend fun proceed(request: CallRequest): CmsResult<JsonElement>
}

/** The one generic client every feature module calls through. */
@InternalCmsApi
public interface CmsFunctionClient {
    public suspend fun call(
        function: CmsFunction,
        body: JsonElement,
        idempotencyKey: String? = null,
    ): CmsResult<JsonElement>
}

/**
 * JSON settings for DTOs: responses ignore unknown keys (the server may add fields);
 * requests leave out null fields, because the API rejects unknown or extra keys.
 */
@InternalCmsApi
public object CmsJson {
    public val json: Json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }

    public const val UNPARSEABLE_RESPONSE: String = "UNPARSEABLE_RESPONSE"
}

/** Typed call: encodes [request] and decodes the response into [Res]. */
@InternalCmsApi
public suspend inline fun <reified Req, reified Res> CmsFunctionClient.callTyped(
    function: CmsFunction,
    request: Req,
    idempotencyKey: String? = null,
): CmsResult<Res> =
    when (val result = call(function, CmsJson.json.encodeToJsonElement(request), idempotencyKey)) {
        is CmsResult.Failure -> result
        is CmsResult.Success ->
            try {
                CmsResult.Success(CmsJson.json.decodeFromJsonElement<Res>(result.value))
            } catch (e: IllegalArgumentException) {
                CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE, e))
            }
    }

@PublishedApi
internal const val HTTP_OK: Int = 200
