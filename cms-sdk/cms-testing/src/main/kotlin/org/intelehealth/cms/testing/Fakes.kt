package org.intelehealth.cms.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.FileVault
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.HttpResponse
import org.intelehealth.cms.core.LocalCache
import org.intelehealth.cms.core.Outbox
import org.intelehealth.cms.core.OutboxStatus
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId

/** One call a module made. */
public class RecordedCall(
    public val function: CmsFunction,
    public val body: JsonElement,
    public val idempotencyKey: String?,
)

/** Answers calls from a queue per function; unscripted calls succeed with JSON null. */
public class ScriptedFunctionClient : CmsFunctionClient {
    public val calls: MutableList<RecordedCall> = mutableListOf()
    private val answers = mutableMapOf<CmsFunction, ArrayDeque<CmsResult<JsonElement>>>()

    public fun answer(
        function: CmsFunction,
        result: CmsResult<JsonElement>,
    ) {
        answers.getOrPut(function) { ArrayDeque() }.addLast(result)
    }

    override suspend fun call(
        function: CmsFunction,
        body: JsonElement,
        idempotencyKey: String?,
    ): CmsResult<JsonElement> {
        calls += RecordedCall(function, body, idempotencyKey)
        return answers[function]?.removeFirstOrNull() ?: CmsResult.Success(JsonNull)
    }
}

/** One queued outbox item. */
public class QueuedItem(
    public val id: String,
    public val function: CmsFunction,
    public var body: JsonObject,
    public var principal: PrincipalId?,
    public val binding: Binding?,
) {
    public val isParked: Boolean get() = principal == null
}

/** Keeps queued writes in memory in order; nothing is sent. */
public class RecordingOutbox : Outbox {
    public val items: MutableList<QueuedItem> = mutableListOf()
    private val discarded = mutableSetOf<String>()
    private var next = 0
    private val changes = MutableStateFlow(0)

    override suspend fun enqueue(
        function: CmsFunction,
        body: JsonObject,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<OutboxTicket> {
        val item = QueuedItem("ticket-${++next}", function, body, principal, binding)
        items += item
        changes.value++
        return CmsResult.Success(OutboxTicket(item.id, status(item)))
    }

    override fun observe(ticketId: String): Flow<OutboxStatus> =
        changes.map {
            items.firstOrNull { it.id == ticketId }?.let(::status)
                ?: if (ticketId in discarded) OutboxStatus.Discarded else OutboxStatus.Synced
        }

    override suspend fun bind(
        bindingKey: String,
        principal: PrincipalId,
    ): Int {
        val parked = items.filter { it.isParked && it.binding?.key == bindingKey }
        parked.forEach { item ->
            item.principal = principal
            val fields = item.binding?.principalFields.orEmpty()
            item.body = JsonObject(item.body + fields.associateWith { JsonPrimitive(principal.value) })
        }
        changes.value++
        return parked.size
    }

    override suspend fun discard(bindingKey: String): Int {
        val unsent = items.filter { it.binding?.key == bindingKey }
        items.removeAll(unsent)
        discarded += unsent.map { it.id }
        changes.value++
        return unsent.size
    }

    /** Ignores [createdBefore]: the fake keeps no times, so every parked item counts. */
    override suspend fun parkedKeys(
        prefix: String,
        createdBefore: Long,
    ): Set<String> =
        items
            .filter { it.isParked }
            .mapNotNull { it.binding?.key?.takeIf { key -> key.startsWith(prefix) } }
            .toSet()

    override suspend fun clearPrincipal(principal: PrincipalId) {
        val removed = items.filter { it.principal == principal }
        items.removeAll(removed)
        discarded += removed.map { it.id }
        changes.value++
    }

    private fun status(item: QueuedItem): OutboxStatus =
        if (item.isParked) OutboxStatus.Parked else OutboxStatus.Pending
}

public class MemoryLocalCache : LocalCache {
    private val values = mutableMapOf<String, JsonElement>()

    override suspend fun read(
        key: String,
        principal: PrincipalId?,
    ): JsonElement? = values["${principal?.value}|$key"]

    override suspend fun write(
        key: String,
        principal: PrincipalId?,
        value: JsonElement,
    ) {
        values["${principal?.value}|$key"] = value
    }

    override suspend fun clearPrincipal(principal: PrincipalId) {
        values.keys.removeAll { it.startsWith("${principal.value}|") }
    }
}

/** Starts in gateway mode ([AuthState.Delegated]); set [isGateway] and [state] to test principal mode. */
public class TestAuthManager : AuthManager {
    override val state: MutableStateFlow<AuthState> = MutableStateFlow(AuthState.Delegated)
    override var isGateway: Boolean = true
    public var token: String? = null
    public var lockedUntilMillis: Long? = null

    override fun bearerToken(): String? = token

    override fun onOtpSent(userId: String) {
        state.value = AuthState.OtpSent(userId)
    }

    override fun onSignedIn(
        principal: PrincipalId,
        token: String,
    ) {
        this.token = token
        state.value = AuthState.SignedIn(principal)
    }

    override fun signOut() {
        token = null
        state.value = AuthState.SignedOut
    }

    override fun onUnauthenticated(): Unit = signOut()

    override fun onLockedOut(untilEpochMillis: Long) {
        lockedUntilMillis = untilEpochMillis
        state.value = AuthState.LockedOut(untilEpochMillis)
    }

    override fun lockedUntil(): Long? = lockedUntilMillis
}

public class RecordingEventBus : EventBus {
    public val emitted: MutableList<CmsEvent> = mutableListOf()
    override val events: SharedFlow<CmsEvent> = MutableSharedFlow()

    override fun emit(event: CmsEvent) {
        emitted += event
    }
}

/** Unencrypted, in memory: lets tests see exactly what a module stored. */
public class MemoryFileVault : FileVault {
    public val files: MutableMap<String, ByteArray> = mutableMapOf()

    override suspend fun write(
        name: String,
        bytes: ByteArray,
    ) {
        files[name] = bytes.copyOf()
    }

    override suspend fun read(name: String): ByteArray? = files[name]?.copyOf()

    override suspend fun delete(name: String): Boolean = files.remove(name) != null

    override suspend fun exists(name: String): Boolean = name in files

    override suspend fun list(folder: String): List<String> =
        files.keys.filter { it.startsWith("$folder/") && '/' !in it.removePrefix("$folder/") }
}

/** One request a module sent over raw HTTP. */
public class RecordedRequest(
    public val method: String,
    public val url: String,
    public val headers: Map<String, String>,
    public val body: ByteArray,
)

/** Replies from a queue in order; an empty queue answers 200. */
public class ScriptedHttpEngine : HttpEngine {
    public val requests: MutableList<RecordedRequest> = mutableListOf()
    private val replies = ArrayDeque<Any>()

    public fun reply(
        status: Int,
        body: String = "",
    ) {
        replies.addLast(HttpResponse(status, emptyMap(), body))
    }

    /** The next request throws [error], e.g. an IOException for no network. */
    public fun fail(error: Exception) {
        replies.addLast(error)
    }

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResponse = respond("POST", url, headers, body.encodeToByteArray())

    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse = respond("GET", url, headers, ByteArray(0))

    override suspend fun put(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): HttpResponse = respond("PUT", url, headers, body)

    private fun respond(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): HttpResponse {
        requests += RecordedRequest(method, url, headers, body.copyOf())
        val next = replies.removeFirstOrNull() ?: return HttpResponse(OK, emptyMap(), "")
        if (next is Exception) throw next
        return next as HttpResponse
    }

    private companion object {
        const val OK = 200
    }
}
