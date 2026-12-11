package org.intelehealth.cms.core.internal.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxHandler
import org.intelehealth.cms.core.ResolvedConfig
import org.intelehealth.cms.core.SyncStatus
import org.intelehealth.cms.core.internal.network.ErrorMapper
import org.intelehealth.cms.core.internal.store.OutboxDao
import org.intelehealth.cms.core.internal.store.OutboxEntity
import org.intelehealth.cms.core.internal.store.OutboxState
import org.intelehealth.cms.core.internal.store.StateCount

private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000

internal enum class DrainResult { DONE, RETRY }

/**
 * Sends pending outbox items in order per principal. A retryable failure (network,
 * server, expired session, lockout) stops that principal's queue so later items never
 * overtake it; other principals continue. A permanent failure marks the item failed
 * and moves on.
 */
internal class SyncEngine(
    private val dao: OutboxDao,
    private val client: CmsFunctionClient,
    private val events: EventBus,
    private val clock: Clock,
    private val config: () -> ResolvedConfig,
    private val handlers: () -> Map<CmsFunction, OutboxHandler> = { emptyMap() },
) {
    private val mutex = Mutex()
    private val lastSuccess = MutableStateFlow<Long?>(null)
    private val lastError = MutableStateFlow<CmsError?>(null)
    private val mutableStatus = MutableStateFlow(SyncStatus.EMPTY)

    val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

    fun onCounts(counts: List<StateCount>) {
        val byState = counts.associate { it.state to it.count }
        mutableStatus.value =
            SyncStatus(
                pending = byState[OutboxState.PENDING] ?: 0,
                parked = byState[OutboxState.PARKED] ?: 0,
                failed = byState[OutboxState.FAILED] ?: 0,
                lastSuccessMillis = lastSuccess.value,
                lastError = lastError.value,
            )
    }

    suspend fun drain(): DrainResult =
        mutex.withLock {
            var retry = false
            val blocked = mutableSetOf<String?>()
            dao.pending().forEach { item ->
                if (item.principal in blocked) return@forEach
                if (!send(item)) {
                    blocked += item.principal
                    retry = true
                }
            }
            dao.pruneSynced(clock.nowMillis() - config().maxQueueAgeDays * MILLIS_PER_DAY)
            if (retry) DrainResult.RETRY else DrainResult.DONE
        }

    /** Returns false when the item should be retried later. */
    private suspend fun send(item: OutboxEntity): Boolean {
        val function = CmsFunction(item.category, item.service, item.name)
        val body = CmsJson.json.parseToJsonElement(item.body)
        return when (val result = dispatch(function, body, item.id)) {
            is CmsResult.Success -> {
                markSynced(item, function)
                true
            }
            is CmsResult.Failure -> handleFailure(item, function, result.error)
        }
    }

    private suspend fun dispatch(
        function: CmsFunction,
        body: JsonElement,
        idempotencyKey: String,
    ): CmsResult<JsonElement> {
        if (!function.isLocal) return client.call(function, body, idempotencyKey)
        val handler = handlers()[function]
        return when {
            handler == null -> CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId(function.service)))
            body !is JsonObject -> CmsResult.Failure(CmsError.PolicyViolation("local step body must be an object"))
            else -> handler.handle(body, idempotencyKey)
        }
    }

    private suspend fun handleFailure(
        item: OutboxEntity,
        function: CmsFunction,
        error: CmsError,
    ): Boolean {
        lastError.value = error
        return when {
            error is CmsError.Conflict && config().treatConflictAsSynced -> {
                markSynced(item, function)
                true
            }
            error.isRetryable || error is CmsError.Unauthenticated || error is CmsError.LockedOut -> {
                dao.update(item.copy(attempts = item.attempts + 1, updatedAt = clock.nowMillis()))
                false
            }
            else -> {
                val (key, status) = ErrorMapper.toStored(error)
                dao.update(
                    item.copy(
                        state = OutboxState.FAILED,
                        attempts = item.attempts + 1,
                        errorKey = key,
                        errorStatus = status,
                        updatedAt = clock.nowMillis(),
                    ),
                )
                events.emit(CmsEvent.OutboxItemFailed(item.id, function, error))
                true
            }
        }
    }

    private suspend fun markSynced(
        item: OutboxEntity,
        function: CmsFunction,
    ) {
        val now = clock.nowMillis()
        dao.update(item.copy(state = OutboxState.SYNCED, attempts = item.attempts + 1, updatedAt = now))
        lastSuccess.value = now
        events.emit(CmsEvent.OutboxItemSynced(item.id, function))
    }
}
