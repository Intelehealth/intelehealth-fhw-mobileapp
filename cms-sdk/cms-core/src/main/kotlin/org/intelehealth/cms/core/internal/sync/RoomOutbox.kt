package org.intelehealth.cms.core.internal.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

internal class RoomOutbox(
    private val dao: OutboxDao,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val scheduler: Scheduler,
) : Outbox {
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
        dao.insert(item)
        if (state == OutboxState.PENDING) scheduler.scheduleSync(immediate = true)
        return CmsResult.Success(OutboxTicket(item.id, toStatus(item)))
    }

    override fun observe(ticketId: String): Flow<OutboxStatus> =
        dao.observe(ticketId).map { it?.let(::toStatus) ?: OutboxStatus.Synced }

    override suspend fun bind(
        bindingKey: String,
        principal: PrincipalId,
    ): Int {
        val parked = dao.parked(bindingKey)
        parked.forEach { item ->
            val fields =
                item.bindingFields
                    ?.split(FIELD_SEPARATOR)
                    ?.filter(String::isNotEmpty)
                    .orEmpty()
            val body = CmsJson.json.parseToJsonElement(item.body) as JsonObject
            val bound = JsonObject(body + fields.associateWith { JsonPrimitive(principal.value) as JsonElement })
            dao.update(
                item.copy(
                    body = CmsJson.json.encodeToString(JsonObject.serializer(), bound),
                    principal = principal.value,
                    state = OutboxState.PENDING,
                    updatedAt = clock.nowMillis(),
                ),
            )
        }
        if (parked.isNotEmpty()) scheduler.scheduleSync(immediate = true)
        return parked.size
    }

    override suspend fun discard(bindingKey: String): Int = dao.deleteParked(bindingKey)

    override suspend fun clearPrincipal(principal: PrincipalId) {
        dao.deleteForPrincipal(principal.value)
    }

    internal companion object {
        const val FIELD_SEPARATOR = ","

        fun toStatus(item: OutboxEntity): OutboxStatus =
            when (item.state) {
                OutboxState.PARKED -> OutboxStatus.Parked
                OutboxState.PENDING -> OutboxStatus.Pending
                OutboxState.SYNCED -> OutboxStatus.Synced
                else -> OutboxStatus.Failed(ErrorMapper.fromStored(item.errorKey, item.errorStatus))
            }
    }
}
