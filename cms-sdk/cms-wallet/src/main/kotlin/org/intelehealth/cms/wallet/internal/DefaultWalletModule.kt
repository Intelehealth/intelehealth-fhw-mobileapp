package org.intelehealth.cms.wallet.internal

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxTicket
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.core.erasePrincipalLocally
import org.intelehealth.cms.core.isoUtc
import org.intelehealth.cms.core.listItems
import org.intelehealth.cms.wallet.api.WalletConsent
import org.intelehealth.cms.wallet.api.WalletModule
import org.intelehealth.cms.wallet.dto.WalletConsentDto
import org.intelehealth.cms.wallet.dto.WalletPurposeDto

internal class DefaultWalletModule(
    private val deps: CoreDependencies,
) : WalletModule {
    override val id: ModuleId = ModuleId.WALLET

    override suspend fun consentDetails(principal: PrincipalId): CmsResult<List<WalletConsent>> =
        read(principal, GET_CONSENT_DETAILS, WalletConsentDto.serializer()) {
            WalletConsent(PurposeId(it.purposeId), it.status, it.updatedAt)
        }

    override suspend fun policyPurposes(principal: PrincipalId): CmsResult<List<Purpose>> =
        read(principal, GET_POLICY_PURPOSES, WalletPurposeDto.serializer()) {
            Purpose(PurposeId(it.purposeId), it.name, it.description, it.required, it.dataPointId)
        }

    override suspend fun grant(
        principal: PrincipalId,
        purposes: List<PurposeId>,
    ): CmsResult<OutboxTicket> {
        if (purposes.isEmpty()) return CmsResult.Failure(CmsError.PolicyViolation("no purposes to grant"))
        return queue(principal, GRANT_CONSENT) {
            putJsonArray("purpose_ids") { purposes.forEach { add(JsonPrimitive(it.value)) } }
        }
    }

    override suspend fun revoke(
        principal: PrincipalId,
        purpose: PurposeId,
    ): CmsResult<OutboxTicket> = queue(principal, REVOKE_PURPOSE) { put("purpose_id", purpose.value) }

    override suspend fun globalErasure(principal: PrincipalId): CmsResult<String> {
        if (!isGateway) return gatewayOnly()
        // Earlier revocations go first, so they reach the CMS even if the erasure is refused later;
        // while one must wait (e.g. offline), the erasure waits too, or it would be discarded unsent.
        deps.sendWithdrawals(principal)?.let { return CmsResult.Failure(it) }
        return when (val result = deps.client.call(SYNC, body(principal, GLOBAL_ERASURE) {})) {
            is CmsResult.Failure -> result
            is CmsResult.Success -> {
                val requestId = result.value.idField() ?: "global-erasure"
                deps.erasePrincipalLocally(principal, requestId)
                CmsResult.Success(requestId)
            }
        }
    }

    private suspend fun <D, T> read(
        principal: PrincipalId,
        action: String,
        serializer: KSerializer<D>,
        toModel: (D) -> T,
    ): CmsResult<List<T>> {
        if (!isGateway) return gatewayOnly()
        return when (val result = deps.client.call(SYNC, body(principal, action) {})) {
            is CmsResult.Failure -> result
            is CmsResult.Success ->
                decodeList(result.value, serializer)?.let { CmsResult.Success(it.map(toModel)) }
                    ?: CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))
        }
    }

    private suspend fun queue(
        principal: PrincipalId,
        action: String,
        extra: JsonObjectBuilder.() -> Unit,
    ): CmsResult<OutboxTicket> {
        if (!isGateway) return gatewayOnly()
        val body =
            body(principal, action) {
                extra()
                put("timestamp_updated", isoUtc(deps.clock.nowMillis()))
            }
        return deps.outbox.enqueue(SYNC, body, principal)
    }

    /** Wallet sync needs the API key scope, which only the fiduciary's gateway holds. */
    private val isGateway: Boolean get() = deps.auth.isGateway

    private fun gatewayOnly(): CmsResult.Failure = CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId.WALLET))

    private fun body(
        principal: PrincipalId,
        action: String,
        extra: JsonObjectBuilder.() -> Unit,
    ): JsonObject =
        buildJsonObject {
            put("action", action)
            put("user_id", principal.value)
            extra()
        }

    companion object {
        /** Path inferred from the architecture doc's "wallet/sync" (open question B1). */
        val SYNC = CmsFunction("wallet", "wallet", "sync")

        const val GET_CONSENT_DETAILS = "GET_CONSENT_DETAILS"
        const val GET_POLICY_PURPOSES = "GET_POLICY_PURPOSES"
        const val GRANT_CONSENT = "GRANT_CONSENT"
        const val REVOKE_PURPOSE = "REVOKE_PURPOSE"
        const val GLOBAL_ERASURE = "GLOBAL_ERASURE"
    }
}

private fun JsonElement.idField(): String? =
    (this as? JsonObject)?.let { obj ->
        ID_FIELDS.firstNotNullOfOrNull { (obj[it] as? JsonPrimitive)?.contentOrNull }
    }

private val ID_FIELDS = listOf("request_id", "id")

private fun <D> decodeList(
    json: JsonElement,
    serializer: KSerializer<D>,
): List<D>? {
    val items = json.listItems(WALLET_LIST_KEYS) ?: return null
    return try {
        CmsJson.json.decodeFromJsonElement(ListSerializer(serializer), items)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private val WALLET_LIST_KEYS = listOf("consents", "purposes", "items", "data", "results")

private const val HTTP_OK = 200
