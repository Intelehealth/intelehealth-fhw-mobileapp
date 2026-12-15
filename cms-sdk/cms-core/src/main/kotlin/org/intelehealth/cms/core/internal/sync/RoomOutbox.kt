package org.intelehealth.cms.core.internal.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.Outbox
import org.intelehealth.cms.core.OutboxStatus
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Scheduler
import org.intelehealth.cms.core.internal.network.ErrorMapper
import org.intelehealth.cms.core.internal.store.OutboxDao
import org.intelehealth.cms.core.internal.store.OutboxEntity
import org.intelehealth.cms.core.internal.store.OutboxState

/** [daoProvider] waits for the database, which opens in the background (CoreRuntime). */
internal class RoomOutbox(
    private val daoProvider: suspend () -> OutboxDao,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val scheduler: Scheduler,
) : Outbox {
    constructor(dao: OutboxDao, clock: Clock, ids: IdGenerator, scheduler: Scheduler) :
        this({ dao }, clock, ids, scheduler)

    private suspend fun dao(): OutboxDao = daoProvider()

    // Serialises seq assignment; the SDK runs in one process.
    private val seqLock = Mutex()

    override suspend fun enqueue(
        function: CmsFunction,
        body: JsonObject,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<OutboxTicket> {
        if (principal == null && binding == null) {
            return CmsResult.Failure(CmsError.PolicyViolation("a queued write needs a principal or a binding"))
        }
        val now = clock.nowMillis()
        val state = if (principal == null) OutboxState.PARKED else OutboxState.PENDING
        val item =
            OutboxEntity(
                id = ids.newId(),
                category = function.category,
                service = function.service,
                name = function.name,
                body = CmsJson.json.encodeToString(JsonObject.serializer(), body),
                principal = principal?.value,
                bindingKey = binding?.key,
                bindingFields = binding?.principalFields?.joinToString(FIELD_SEPARATOR),
                state = state,
                attempts = 0,
                errorKey = null,
                errorStatus = null,
                createdAt = now,
                updatedAt = now,
            )
        try {
            seqLock.withLock {
                val outbox = dao()
                outbox.insert(item.withSeq(outbox.maxSeq() + 1))
            }
        } catch (
            @Suppress("TooGenericExceptionCaught") e: RuntimeException,
        ) {
            // The database could not be opened or written (e.g. disk full): the caller keeps its data.
            return CmsResult.Failure(CmsError.Other(0, LOCAL_STORAGE, e))
        }
        if (state == OutboxState.PENDING) scheduler.scheduleSync(immediate = false)
        return CmsResult.Success(OutboxTicket(item.id, toStatus(item)))
    }

    override fun observe(ticketId: String): Flow<OutboxStatus> =
        flow { emitAll(dao().observe(ticketId)) }.map { it?.let(::toStatus) ?: OutboxStatus.Synced }

    override suspend fun bind(
        bindingKey: String,
        principal: PrincipalId,
    ): Int {
        val parked = dao().parked(bindingKey)
        parked.forEach { item ->
            val fields =
                item.bindingFields
                    ?.split(FIELD_SEPARATOR)
                    ?.filter(String::isNotEmpty)
                    .orEmpty()
            val body = CmsJson.json.parseToJsonElement(item.body) as JsonObject
            val bound = JsonObject(body + fields.associateWith { JsonPrimitive(principal.value) as JsonElement })
            dao().update(
                item.copy(
                    body = CmsJson.json.encodeToString(JsonObject.serializer(), bound),
                    principal = principal.value,
                    state = OutboxState.PENDING,
                    updatedAt = clock.nowMillis(),
                ),
            )
        }
        if (parked.isNotEmpty()) scheduler.scheduleSync(immediate = false)
        return parked.size
    }

    override suspend fun discard(bindingKey: String): Int = dao().discardUnsent(bindingKey, clock.nowMillis())

    override suspend fun parkedKeys(
        prefix: String,
        createdBefore: Long,
    ): Set<String> = dao().parkedKeys(prefix, createdBefore).toSet()

    override suspend fun clearPrincipal(principal: PrincipalId) {
        dao().eraseForPrincipal(principal.value, clock.nowMillis())
    }

    internal companion object {
        const val FIELD_SEPARATOR = ","
        const val LOCAL_STORAGE = "local_storage"

        fun toStatus(item: OutboxEntity): OutboxStatus =
            when (item.state) {
                OutboxState.PARKED -> OutboxStatus.Parked
                OutboxState.PENDING -> OutboxStatus.Pending
                OutboxState.SYNCED -> OutboxStatus.Synced
                OutboxState.DISCARDED -> OutboxStatus.Discarded
                else -> OutboxStatus.Failed(ErrorMapper.fromStored(item.errorKey, item.errorStatus))
            }
    }
}

private fun OutboxEntity.withSeq(seq: Long): OutboxEntity =
    OutboxEntity(
        id,
        category,
        service,
        name,
        body,
        principal,
        bindingKey,
        bindingFields,
        state,
        attempts,
        errorKey,
        errorStatus,
        createdAt,
        updatedAt,
        seq,
    )
