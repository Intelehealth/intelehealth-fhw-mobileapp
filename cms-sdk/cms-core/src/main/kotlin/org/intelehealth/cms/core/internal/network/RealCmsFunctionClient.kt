package org.intelehealth.cms.core.internal.network

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import org.intelehealth.cms.core.AuditEvent
import org.intelehealth.cms.core.AuditSink
import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.CallChain
import org.intelehealth.cms.core.CallInterceptor
import org.intelehealth.cms.core.CallRequest
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.HttpResponse
import java.io.IOException

private val SUCCESS = 200..299

/**
 * One generic call for every module: category, service, func, body -> result.
 * Runs interceptors, adds credential headers, maps errors, records an audit event,
 * and updates auth state on 401 and 429.
 */
internal class RealCmsFunctionClient(
    private val transport: Transport,
    private val engine: () -> HttpEngine,
    private val interceptors: List<CallInterceptor>,
    private val auth: AuthManager,
    private val audit: AuditSink,
    private val clock: Clock,
    private val lockoutFallbackSeconds: () -> Int,
) : CmsFunctionClient {
    override suspend fun call(
        function: CmsFunction,
        body: JsonElement,
        idempotencyKey: String?,
    ): CmsResult<JsonElement> {
        val request = CallRequest(function, body, emptyMap(), idempotencyKey)
        return Chain(0, request).proceed(request)
    }

    private inner class Chain(
        private val index: Int,
        override val request: CallRequest,
    ) : CallChain {
        override suspend fun proceed(request: CallRequest): CmsResult<JsonElement> =
            if (index < interceptors.size) {
                interceptors[index].intercept(Chain(index + 1, request))
            } else {
                execute(request)
            }
    }

    private suspend fun execute(request: CallRequest): CmsResult<JsonElement> {
        val lockedUntil = auth.lockedUntil()
        if (lockedUntil != null) return CmsResult.Failure(CmsError.LockedOut(lockedUntil))
        return when (val target = transport.target(request.function)) {
            is CmsResult.Failure -> target
            is CmsResult.Success -> send(request, target.value)
        }
    }

    private suspend fun send(
        request: CallRequest,
        target: Target,
    ): CmsResult<JsonElement> {
        val headers =
            buildMap {
                put("Content-Type", "application/json")
                put("Accept", "application/json")
                request.idempotencyKey?.let { put("Idempotency-Key", it) }
                putAll(target.headers)
                putAll(request.headers)
            }
        val payload = CmsJson.json.encodeToString(JsonElement.serializer(), request.body)

        val started = clock.nowMillis()
        val response: HttpResponse =
            try {
                engine().post(target.url, headers, payload)
            } catch (e: IOException) {
                record(request.function, null, "network", started)
                return CmsResult.Failure(CmsError.Network(e))
            }

        val result = toResult(response)
        record(request.function, response.status, (result as? CmsResult.Failure)?.error?.key ?: "ok", started)
        return result
    }

    private fun toResult(response: HttpResponse): CmsResult<JsonElement> {
        if (response.status in SUCCESS) {
            return try {
                val json = if (response.body.isBlank()) JsonNull else CmsJson.json.parseToJsonElement(response.body)
                CmsResult.Success(json)
            } catch (e: SerializationException) {
                CmsResult.Failure(CmsError.Other(response.status, CmsJson.UNPARSEABLE_RESPONSE, e))
            }
        }
        val error =
            ErrorMapper.fromResponse(
                response.status,
                response.body,
                response.headers,
                clock.nowMillis(),
                lockoutFallbackSeconds(),
            )
        when (error) {
            CmsError.Unauthenticated -> auth.onUnauthenticated()
            is CmsError.LockedOut -> auth.onLockedOut(error.untilEpochMillis)
            else -> Unit
        }
        return CmsResult.Failure(error)
    }

    private fun record(
        function: CmsFunction,
        status: Int?,
        outcome: String,
        started: Long,
    ) {
        val now = clock.nowMillis()
        audit.record(AuditEvent(function.path, status, outcome, now - started, now))
    }
}
