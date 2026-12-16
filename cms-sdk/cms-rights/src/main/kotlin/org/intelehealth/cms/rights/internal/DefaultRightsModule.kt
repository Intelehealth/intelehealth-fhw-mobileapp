package org.intelehealth.cms.rights.internal

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.cacheThenRefresh
import org.intelehealth.cms.core.callTyped
import org.intelehealth.cms.core.erasePrincipalLocally
import org.intelehealth.cms.core.listItems
import org.intelehealth.cms.jurisdiction.DataPrincipalRight
import org.intelehealth.cms.rights.api.Correction
import org.intelehealth.cms.rights.api.CorrectionRecord
import org.intelehealth.cms.rights.api.Nomination
import org.intelehealth.cms.rights.api.Nominee
import org.intelehealth.cms.rights.api.PurgeRequest
import org.intelehealth.cms.rights.api.RightsModule
import org.intelehealth.cms.rights.api.RightsRequest
import org.intelehealth.cms.rights.dto.CorrectionDto
import org.intelehealth.cms.rights.dto.CorrectionRequestDto
import org.intelehealth.cms.rights.dto.ErasureRequestDto
import org.intelehealth.cms.rights.dto.NominationDto
import org.intelehealth.cms.rights.dto.NominationRequestDto
import org.intelehealth.cms.rights.dto.PurgeRequestDto
import org.intelehealth.cms.rights.dto.RequestResultDto
import org.intelehealth.cms.rights.dto.RevokeNominationDto
import org.intelehealth.cms.rights.dto.UserOnlyDto

internal class DefaultRightsModule(
    private val deps: CoreDependencies,
) : RightsModule {
    override val id: ModuleId = ModuleId.RIGHTS

    override suspend fun requestErasure(
        principal: PrincipalId,
        reason: String?,
    ): CmsResult<RightsRequest> {
        if (!deps.pack.rights.supports(DataPrincipalRight.ERASURE)) return refused(DataPrincipalRight.ERASURE)
        // Earlier withdrawals go first, so they reach the CMS even if the erasure is refused later;
        // while one must wait (e.g. offline), the erasure waits too, or it would be discarded unsent.
        deps.sendWithdrawals(principal)?.let { return CmsResult.Failure(it) }
        val body = ErasureRequestDto(principal.value, reason?.trim()?.ifEmpty { null })
        val result = deps.client.callTyped<ErasureRequestDto, RequestResultDto>(ERASURE, body).toRequest()
        if (result is CmsResult.Success) {
            deps.erasePrincipalLocally(principal, result.value.requestId)
        }
        return result
    }

    override suspend fun requestCorrection(
        principal: PrincipalId,
        correction: Correction,
    ): CmsResult<RightsRequest> {
        if (!deps.pack.rights.supports(DataPrincipalRight.CORRECTION)) return refused(DataPrincipalRight.CORRECTION)
        if (correction.field.isBlank() || correction.correctedValue.isBlank()) {
            return CmsResult.Failure(CmsError.PolicyViolation("a correction needs a field and a value"))
        }
        val body =
            CorrectionRequestDto(principal.value, correction.field, correction.correctedValue, correction.reason)
        return deps.client.callTyped<CorrectionRequestDto, RequestResultDto>(SUBMIT_CORRECTION, body).toRequest()
    }

    override fun corrections(principal: PrincipalId): Flow<CmsResult<List<CorrectionRecord>>> =
        list(DataPrincipalRight.CORRECTION, principal, LIST_CORRECTIONS, CorrectionDto.serializer()) {
            CorrectionRecord(it.id, it.fieldName, it.status, it.createdAt)
        }

    override suspend fun nominate(
        principal: PrincipalId,
        nominee: Nominee,
    ): CmsResult<RightsRequest> {
        if (!deps.pack.rights.supports(DataPrincipalRight.NOMINATION)) return refused(DataPrincipalRight.NOMINATION)
        if (nominee.name.isBlank() || nominee.relationship.isBlank()) {
            return CmsResult.Failure(CmsError.PolicyViolation("a nominee needs a name and a relationship"))
        }
        val body = NominationRequestDto(principal.value, nominee.name.trim(), nominee.relationship, nominee.contact)
        return deps.client.callTyped<NominationRequestDto, RequestResultDto>(CREATE_NOMINATION, body).toRequest()
    }

    override fun nominations(principal: PrincipalId): Flow<CmsResult<List<Nomination>>> =
        list(DataPrincipalRight.NOMINATION, principal, LIST_NOMINATIONS, NominationDto.serializer()) {
            Nomination(it.id, it.nomineeName, it.relationship, it.status)
        }

    override suspend fun revokeNomination(
        principal: PrincipalId,
        nominationId: String,
    ): CmsResult<RightsRequest> {
        if (!deps.pack.rights.supports(DataPrincipalRight.NOMINATION)) return refused(DataPrincipalRight.NOMINATION)
        val body = RevokeNominationDto(principal.value, nominationId)
        return deps.client.callTyped<RevokeNominationDto, RequestResultDto>(REVOKE_NOMINATION, body).toRequest()
    }

    override fun purgeRequests(principal: PrincipalId): Flow<CmsResult<List<PurgeRequest>>> =
        list(DataPrincipalRight.ERASURE, principal, LIST_PURGE_REQUESTS, PurgeRequestDto.serializer()) {
            PurgeRequest(it.id, it.status, it.requestedAt)
        }

    private fun refused(right: DataPrincipalRight): CmsResult.Failure =
        CmsResult.Failure(CmsError.PolicyViolation("${right.value} is not a right in ${deps.pack.id}"))

    private fun <D, T> list(
        right: DataPrincipalRight,
        principal: PrincipalId,
        function: CmsFunction,
        serializer: KSerializer<D>,
        toModel: (D) -> T,
    ): Flow<CmsResult<List<T>>> {
        if (!deps.pack.rights.supports(right)) return flowOf(refused(right))
        val body = CmsJson.json.encodeToJsonElement(UserOnlyDto.serializer(), UserOnlyDto(principal.value))
        return deps.cacheThenRefresh("rights.${function.name}", principal, function, body) { json ->
            decodeList(json, serializer)?.map(toModel)
        }
    }

    private companion object {
        // Paths inferred from the architecture doc (open question B1).
        val ERASURE = CmsFunction("rights", "erasure", "erasure_request")
        val SUBMIT_CORRECTION = CmsFunction("rights", "corrections", "submit_correction")
        val LIST_CORRECTIONS = CmsFunction("rights", "corrections", "list_corrections")
        val CREATE_NOMINATION = CmsFunction("rights", "nominations", "create_nomination")
        val LIST_NOMINATIONS = CmsFunction("rights", "nominations", "list_nominations")
        val REVOKE_NOMINATION = CmsFunction("rights", "nominations", "revoke_nomination")
        val LIST_PURGE_REQUESTS = CmsFunction("rights", "purge", "list_purge_requests")
    }
}

/** A request the CMS accepted needs an id to track it; a response without one is unreadable. */
private fun CmsResult<RequestResultDto>.toRequest(): CmsResult<RightsRequest> =
    when (this) {
        is CmsResult.Failure -> this
        is CmsResult.Success -> {
            val id = value.requestId ?: value.id
            if (id == null) {
                CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))
            } else {
                CmsResult.Success(RightsRequest(id, value.status.orEmpty()))
            }
        }
    }

private fun <D> decodeList(
    json: JsonElement,
    serializer: KSerializer<D>,
): List<D>? {
    val items = json.listItems() ?: return null
    return try {
        CmsJson.json.decodeFromJsonElement(ListSerializer(serializer), items)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private const val HTTP_OK = 200
