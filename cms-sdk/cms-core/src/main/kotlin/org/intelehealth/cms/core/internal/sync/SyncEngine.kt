package org.intelehealth.cms.core.internal.sync

import kotlinx.coroutines.CancellationException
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
 * Sends pending outbox items in queue order per principal. A retryable failure (network,
 * server, expired session, lockout) stops that principal's queue so later items never
 * overtake it; other principals continue. A permanent failure marks the item failed, and
 * with it every later item queued under the same binding: a consent record must not go
 * out pointing at an audio upload that failed. An unexpected exception fails that item
 * only, so one bad item cannot stop the whole queue.
 *
 * Principal mode ([signedInPrincipal] set): an item is sent only while its own principal
 * is signed in, so it never goes out with another patient's token. Other items wait
 * without retrying; signing in schedules a sync.
 */
@Suppress("TooManyFunctions")
internal class SyncEngine(
    private val daoProvider: suspend () -> OutboxDao,
    private val client: CmsFunctionClient,
    private val events: EventBus,
    private val clock: Clock,
    private val config: () -> ResolvedConfig,
    private val signedInPrincipal: (() -> String?)? = null,
    private val handlers: () -> Map<CmsFunction, OutboxHandler> = { emptyMap() },
) {
    @Suppress("LongParameterList")
    constructor(
        dao: OutboxDao,
        client: CmsFunctionClient,
        events: EventBus,
        clock: Clock,
        config: () -> ResolvedConfig,
        signedInPrincipal: (() -> String?)? = null,
        handlers: () -> Map<CmsFunction, OutboxHandler> = { emptyMap() },
    ) : this({ dao }, client, events, clock, config, signedInPrincipal, handlers)

    private val mutex = Mutex()
    private val lastSuccess = MutableStateFlow<Long?>(null)
    private val lastError = MutableStateFlow<CmsError?>(null)
    private val mutableStatus = MutableStateFlow(SyncStatus.EMPTY)

    val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

    private var counts: Map<String, Int> = emptyMap()

    fun onCounts(counts: List<StateCount>) {
        this.counts = counts.associate { it.state to it.count }
        publish()
    }

    /** Rebuilds [status] whenever counts, the last success or the last error change. */
    private fun publish() {
        mutableStatus.value =
            SyncStatus(
                pending = counts[OutboxState.PENDING] ?: 0,
                parked = counts[OutboxState.PARKED] ?: 0,
                failed = counts[OutboxState.FAILED] ?: 0,
                lastSuccessMillis = lastSuccess.value,
                lastError = lastError.value,
            )
    }

    /**
     * Sends every pending item. Items queued while it runs are sent in further passes, so a write
     * made during a drain is not left waiting for the next scheduled sync. [lastError] is the
     * error of this drain only: a clean drain clears an old one.
     */
    suspend fun drain(): DrainResult =
        mutex.withLock {
            lastError.value = null
            val run = Run(signedInPrincipal?.invoke())
            val seen = mutableSetOf<String>()
            var passes = 0
            while (passes++ < MAX_PASSES) {
                val fresh = dao().pending().filter { it.id !in seen }
                if (fresh.isEmpty()) break
                fresh.forEach { item ->
                    seen += item.id
                    run.handle(item)
                }
            }
            dao().pruneSynced(clock.nowMillis() - config().maxQueueAgeDays * MILLIS_PER_DAY)
            publish()
            if (run.retry) DrainResult.RETRY else DrainResult.DONE
        }

    /**
     * Before an erasure request: sends [principal]'s pending items in queue order up to and
     * including their last withdrawal ([isWithdrawal]), so a withdrawal never overtakes the consent
     * it withdraws. What is queued after it is not sent (it is discarded with their data if the
     * erasure is accepted). Stops at the first item that must wait (e.g. offline, or another
     * principal signed in). Null when no withdrawal is left waiting; otherwise why one waits: the
     * erasure must not be requested yet, or the withdrawal would be discarded with the patient's data.
     */
    suspend fun sendWithdrawals(
        principal: String,
        isWithdrawal: (CmsFunction, JsonObject) -> Boolean,
    ): CmsError? =
        mutex.withLock {
            val withdraws = { item: OutboxEntity ->
                (CmsJson.json.parseToJsonElement(item.body) as? JsonObject)
                    ?.let { isWithdrawal(item.function(), it) } == true
            }
            val queued = dao().pending().filter { it.principal == principal }
            val toSend = queued.take(queued.indexOfLast(withdraws) + 1)
            val run = Run(signedInPrincipal?.invoke())
            toSend.forEach { run.handle(it) }
            publish()
            val waiting = toSend.filter(withdraws).any { dao().stillPending(it.id) != null }
            when {
                !waiting -> null
                // A send had to wait (offline, server, lockout): its error.
                run.retry -> lastError.value ?: CmsError.Network(null)
                // Not sent: another principal is signed in.
                else -> CmsError.Unauthenticated
            }
        }

    private enum class Outcome { SENT, RETRY, FAILED }

    /** State of one drain. */
    private inner class Run(
        private val signedIn: String?,
    ) {
        var retry = false
        private val blocked = mutableSetOf<String?>()
        private val failedBindings = mutableSetOf<String>()

        suspend fun handle(snapshot: OutboxEntity) {
            // Re-read: an erasure or discard since the pass began must not be sent.
            val item = dao().stillPending(snapshot.id) ?: return
            when {
                item.principal in blocked -> Unit
                item.bindingKey != null && item.bindingKey in failedBindings ->
                    markFailed(item, CmsError.PolicyViolation(DEPENDENT_FAILED))
                signedInPrincipal != null && item.principal != signedIn -> blocked += item.principal
                else -> onOutcome(item, sendSafely(item))
            }
        }

        private fun onOutcome(
            item: OutboxEntity,
            outcome: Outcome,
        ) {
            when (outcome) {
                Outcome.SENT -> Unit
                Outcome.RETRY -> {
                    blocked += item.principal
                    retry = true
                }
                Outcome.FAILED -> item.bindingKey?.let(failedBindings::add)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // any exception: fail this item, keep the queue moving
    private suspend fun sendSafely(item: OutboxEntity): Outcome =
        try {
            send(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            markFailed(item, CmsError.Other(0, UNEXPECTED, e))
            Outcome.FAILED
        }

    private suspend fun send(item: OutboxEntity): Outcome {
        val function = item.function()
        val body = CmsJson.json.parseToJsonElement(item.body)
        return when (val result = dispatch(function, body, item.id)) {
            is CmsResult.Success -> {
                markSynced(item, function)
                Outcome.SENT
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
    ): Outcome =
        when {
            error is CmsError.Conflict && config().treatConflictAsSynced -> {
                markSynced(item, function)
                Outcome.SENT
            }
            error.waitsAndRetries() && !givesUp(item, error) -> {
                lastError.value = error
                dao().finishSend(
                    item.id,
                    OutboxState.PENDING,
                    item.errorKey,
                    item.errorStatus,
                    clock.nowMillis(),
                    serverErrors(error),
                )
                Outcome.RETRY
            }
            else -> {
                markFailed(item, error)
                Outcome.FAILED
            }
        }

    private fun CmsError.waitsAndRetries(): Boolean =
        isRetryable || this is CmsError.Unauthenticated || this is CmsError.LockedOut

    /**
     * A retry ends in FAILED, so it stops holding back the principal's later items, once the server
     * answered 5xx on [MAX_SERVER_ATTEMPTS] tries; only those count ([serverErrors]). No age limit:
     * being offline, waiting for sign-in or a lockout is the phone's state, not the item's, and a
     * consent may wait weeks (parked for an OpenMRS ID, then offline) before it can go.
     * [retryFailed] requeues what failed.
     */
    private fun givesUp(
        item: OutboxEntity,
        error: CmsError,
    ): Boolean = error is CmsError.Server && item.attempts + 1 >= MAX_SERVER_ATTEMPTS

    /** Only the server's 5xx answers count towards [MAX_SERVER_ATTEMPTS]. */
    private fun serverErrors(error: CmsError): Int = if (error is CmsError.Server) 1 else 0

    /**
     * Puts every failed item back in the queue with a fresh count (e.g. after a long gateway
     * outage). Items that fail for good fail again; returns how many were requeued.
     */
    suspend fun retryFailed(): Int = mutex.withLock { dao().retryFailed(clock.nowMillis()) }

    private suspend fun markFailed(
        item: OutboxEntity,
        error: CmsError,
    ) {
        lastError.value = error
        val (key, status) = ErrorMapper.toStored(error)
        // 0 rows: erased or discarded during the send; it stays that way and nothing is announced.
        val now = clock.nowMillis()
        if (dao().finishSend(item.id, OutboxState.FAILED, key, status, now, serverErrors(error)) == 0) return
        events.emit(CmsEvent.OutboxItemFailed(item.id, item.function(), error))
    }

    private suspend fun markSynced(
        item: OutboxEntity,
        function: CmsFunction,
    ) {
        val now = clock.nowMillis()
        lastSuccess.value = now
        if (dao().finishSend(item.id, OutboxState.SYNCED, null, null, now, serverErrors = 0) == 0) return
        events.emit(CmsEvent.OutboxItemSynced(item.id, function))
    }

    private suspend fun dao(): OutboxDao = daoProvider()

    private fun OutboxEntity.function() = CmsFunction(category, service, name)

    private companion object {
        /** Passes per drain; bounds a drain while writes keep arriving. */
        const val MAX_PASSES = 5

        /** Tries the server answered 5xx; WorkManager backs off further between each. */
        const val MAX_SERVER_ATTEMPTS = 20
        const val DEPENDENT_FAILED = "an earlier item queued with it failed"
        const val UNEXPECTED = "unexpected"
    }
}
