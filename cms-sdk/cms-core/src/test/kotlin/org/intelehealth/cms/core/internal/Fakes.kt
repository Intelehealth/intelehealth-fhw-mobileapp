package org.intelehealth.cms.core.internal

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.map
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.HttpResponse
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.Scheduler
import org.intelehealth.cms.core.SecureStore
import org.intelehealth.cms.core.internal.store.OutboxDao
import org.intelehealth.cms.core.internal.store.OutboxEntity
import org.intelehealth.cms.core.internal.store.OutboxState
import org.intelehealth.cms.core.internal.store.StateCount

internal class FakeClock(
    var now: Long = 1_000_000L,
) : Clock {
    override fun nowMillis(): Long = now
}

internal class SequentialIds : IdGenerator {
    private var next = 0

    override fun newId(): String = "id-${++next}"
}

internal class MemorySecureStore : SecureStore {
    val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun put(
        key: String,
        value: String?,
    ) {
        if (value == null) values.remove(key) else values[key] = value
    }
}

internal class RecordingScheduler : Scheduler {
    var scheduled = 0

    override fun scheduleSync(immediate: Boolean) {
        scheduled++
    }

    override fun cancelSync() = Unit
}

internal class RecordingEvents : EventBus {
    val emitted = mutableListOf<CmsEvent>()
    override val events: SharedFlow<CmsEvent> = MutableSharedFlow()

    override fun emit(event: CmsEvent) {
        emitted += event
    }
}

internal class Request(
    val url: String,
    val headers: Map<String, String>,
    val body: String,
)

/** Replies with queued responses in order; throws the queued exception when it is one. */
internal class FakeHttpEngine : HttpEngine {
    val requests = mutableListOf<Request>()
    private val replies = ArrayDeque<Any>()

    fun reply(
        status: Int,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
    ) {
        replies += HttpResponse(status, headers, body)
    }

    fun fail(e: Exception) {
        replies += e
    }

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResponse {
        requests += Request(url, headers, body)
        return when (val next = replies.removeFirst()) {
            is Exception -> throw next
            else -> next as HttpResponse
        }
    }

    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse = post(url, headers, "")
}

internal class MemoryOutboxDao : OutboxDao {
    val rows = linkedMapOf<String, OutboxEntity>()
    private val tick = MutableStateFlow(0)

    override suspend fun insert(item: OutboxEntity) {
        rows[item.id] = item
        tick.value++
    }

    override suspend fun update(item: OutboxEntity) {
        rows[item.id] = item
        tick.value++
    }

    override suspend fun maxSeq(): Long = rows.values.maxOfOrNull { it.seq } ?: 0L

    override suspend fun pending(): List<OutboxEntity> =
        rows.values
            .filter { it.state == OutboxState.PENDING }
            .sortedWith(compareBy({ it.seq }, { it.createdAt }, { it.id }))

    override suspend fun stillPending(id: String): OutboxEntity? = rows[id]?.takeIf { it.state == OutboxState.PENDING }

    override suspend fun finishSend(
        id: String,
        state: String,
        errorKey: String?,
        errorStatus: Int?,
        now: Long,
        serverErrors: Int,
    ): Int {
        val row = rows[id]?.takeIf { it.state == OutboxState.PENDING } ?: return 0
        rows[id] =
            row.copy(
                state = state,
                attempts = row.attempts + serverErrors,
                errorKey = errorKey,
                errorStatus = errorStatus,
                updatedAt = now,
            )
        tick.value++
        return 1
    }

    override suspend fun retryFailed(now: Long): Int {
        val failed = rows.values.filter { it.state == OutboxState.FAILED }
        failed.forEach {
            rows[it.id] =
                it.copy(state = OutboxState.PENDING, attempts = 0, errorKey = null, errorStatus = null, updatedAt = now)
        }
        tick.value++
        return failed.size
    }

    override suspend fun parked(key: String): List<OutboxEntity> =
        rows.values.filter { it.bindingKey == key && it.state == OutboxState.PARKED }

    override suspend fun bindParked(
        id: String,
        body: String,
        principal: String,
        now: Long,
    ): Int {
        val row = rows[id]?.takeIf { it.state == OutboxState.PARKED } ?: return 0
        rows[id] = row.copy(body = body, principal = principal, state = OutboxState.PENDING, updatedAt = now)
        tick.value++
        return 1
    }

    override suspend fun parkedKeys(
        prefix: String,
        before: Long,
    ): List<String> =
        rows.values
            .filter { it.state == OutboxState.PARKED && it.createdAt < before }
            .mapNotNull { it.bindingKey?.takeIf { key -> key.startsWith(prefix) } }
            .distinct()

    override suspend fun discardUnsent(
        key: String,
        now: Long,
    ): Int = discard(now) { it.bindingKey == key }

    override suspend fun eraseForPrincipal(
        principal: String,
        now: Long,
    ) {
        discard(now) { it.principal == principal }
        rows.values
            .filter { it.principal == principal }
            .forEach { rows[it.id] = it.copy(body = "{}", principal = null, bindingKey = null, bindingFields = null) }
        tick.value++
    }

    private fun discard(
        now: Long,
        match: (OutboxEntity) -> Boolean,
    ): Int {
        val unsent = setOf(OutboxState.PARKED, OutboxState.PENDING, OutboxState.FAILED)
        val hits = rows.values.filter { it.state in unsent && match(it) }
        hits.forEach { rows[it.id] = it.copy(body = "{}", state = OutboxState.DISCARDED, updatedAt = now) }
        tick.value++
        return hits.size
    }

    override suspend fun pruneSynced(before: Long): Int {
        val done = setOf(OutboxState.SYNCED, OutboxState.DISCARDED)
        val ids = rows.values.filter { it.state in done && it.updatedAt < before }.map { it.id }
        ids.forEach(rows::remove)
        return ids.size
    }

    override fun observe(id: String): Flow<OutboxEntity?> = tick.map { rows[id] }

    override fun counts(): Flow<List<StateCount>> =
        tick.map { rows.values.groupBy { it.state }.map { (state, items) -> StateCount(state, items.size) } }
}
