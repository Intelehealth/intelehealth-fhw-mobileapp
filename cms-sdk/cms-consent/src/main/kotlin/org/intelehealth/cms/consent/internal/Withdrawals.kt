package org.intelehealth.cms.consent.internal

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.intelehealth.cms.consent.api.ConsentWithdrawal
import org.intelehealth.cms.consent.api.Implication
import org.intelehealth.cms.consent.api.WithdrawalImplications
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.core.isoUtc
import org.intelehealth.cms.jurisdiction.DataPrincipalRight

/**
 * withdraw_consent and get_withdrawal_implications. Request and response shapes are
 * provisional until the OpenAPI files arrive (open question B22).
 */
internal class Withdrawals(
    private val deps: CoreDependencies,
) : ConsentWithdrawal {
    override suspend fun withdrawalImplications(
        principal: PrincipalId,
        purposes: List<Purpose>,
    ): CmsResult<WithdrawalImplications> {
        if (!supported) return notSupported()
        val body = request(principal, purposes) {}
        return when (val result = deps.client.call(GET_IMPLICATIONS, body)) {
            is CmsResult.Failure -> result
            is CmsResult.Success -> CmsResult.Success(WithdrawalImplications(implications(result.value)))
        }
    }

    override suspend fun withdraw(
        principal: PrincipalId,
        purposes: List<Purpose>,
        reason: String?,
    ): CmsResult<OutboxTicket> {
        if (purposes.isEmpty()) return CmsResult.Failure(CmsError.PolicyViolation("no purposes to withdraw"))
        return queue(principal, purposes, reason, all = false)
    }

    override suspend fun withdrawAll(
        principal: PrincipalId,
        reason: String?,
    ): CmsResult<OutboxTicket> = queue(principal, emptyList(), reason, all = true)

    private suspend fun queue(
        principal: PrincipalId,
        purposes: List<Purpose>,
        reason: String?,
        all: Boolean,
    ): CmsResult<OutboxTicket> {
        if (!supported) return notSupported()
        val body =
            request(principal, purposes) {
                put("withdraw_all", all)
                reason?.trim()?.takeIf { it.isNotEmpty() }?.let { put("reason", it) }
                put("timestamp_updated", isoUtc(deps.clock.nowMillis()))
            }
        return deps.outbox.enqueue(WITHDRAW, body, principal)
    }

    private val supported: Boolean get() = deps.pack.rights.supports(DataPrincipalRight.WITHDRAWAL)

    private fun notSupported(): CmsResult.Failure =
        CmsResult.Failure(CmsError.PolicyViolation("withdrawal is not a right in ${deps.pack.id}"))

    private fun request(
        principal: PrincipalId,
        purposes: List<Purpose>,
        extra: JsonObjectBuilder.() -> Unit,
    ): JsonObject =
        buildJsonObject {
            put("user_id", principal.value)
            if (purposes.isNotEmpty()) {
                putJsonArray("purpose_ids") { purposes.forEach { add(JsonPrimitive(it.id.value)) } }
                val dataPoints = purposes.mapNotNull { it.dataPointId }
                putJsonArray("data_point_ids") { dataPoints.forEach { add(JsonPrimitive(it)) } }
            }
            extra()
        }

    companion object {
        /** Paths inferred from the architecture doc (open question B1). */
        val WITHDRAW = CmsFunction("consent", "consents", "withdraw_consent")
        val GET_IMPLICATIONS = CmsFunction("consent", "consents", "get_withdrawal_implications")
    }
}

/** Reads `implications` as strings or objects with a description; unknown shapes give no items. */
internal fun implications(response: JsonElement): List<Implication> {
    val list = (response as? JsonObject)?.get("implications") as? JsonArray ?: return emptyList()
    return list.mapNotNull { item ->
        when (item) {
            is JsonPrimitive -> item.takeIf { it.isString }?.let { Implication(null, it.content) }
            is JsonObject -> {
                val text = TEXT_FIELDS.firstNotNullOfOrNull { item.string(it) }
                text?.let { Implication(item.string("purpose_id")?.let(::PurposeId), it) }
            }
            else -> null
        }
    }
}

private val TEXT_FIELDS = listOf("description", "message", "implication")

private fun JsonObject.string(name: String): String? =
    (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.jsonPrimitive?.contentOrNull
