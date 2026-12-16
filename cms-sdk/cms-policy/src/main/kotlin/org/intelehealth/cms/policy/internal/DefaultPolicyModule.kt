package org.intelehealth.cms.policy.internal

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.policy.api.PolicyModule
import org.intelehealth.cms.policy.dto.ActivePolicyDto

internal class DefaultPolicyModule(
    private val deps: CoreDependencies,
) : PolicyModule {
    override val id: ModuleId = ModuleId.POLICY

    override suspend fun activePolicy(refresh: Boolean): CmsResult<ActivePolicy> {
        val cached = cachedPolicy()
        if (!refresh && cached != null) return CmsResult.Success(cached)
        return when (val result = deps.client.call(GET_ACTIVE_POLICY, JsonObject(emptyMap()))) {
            is CmsResult.Success -> store(result.value)
            is CmsResult.Failure ->
                if (result.error.isRetryable && cached != null) CmsResult.Success(cached) else result
        }
    }

    override suspend fun cachedPolicy(): ActivePolicy? =
        deps.cache
            .read(CACHE_KEY, principal = null)
            ?.let(::decode)
            ?.toModel()

    private suspend fun store(response: JsonElement): CmsResult<ActivePolicy> {
        val dto = decode(response) ?: return CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))
        val json = CmsJson.json.encodeToJsonElement(ActivePolicyDto.serializer(), dto)
        deps.cache.write(CACHE_KEY, principal = null, value = json)
        return CmsResult.Success(dto.toModel())
    }

    /** Null when unreadable or without purposes: such a policy can never be consented to. */
    private fun decode(json: JsonElement): ActivePolicyDto? =
        try {
            CmsJson.json.decodeFromJsonElement(ActivePolicyDto.serializer(), json).takeIf { it.purposes.isNotEmpty() }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        const val HTTP_OK = 200
        const val CACHE_KEY = "policy.active"

        /** Path inferred from the architecture doc (open question B1). */
        val GET_ACTIVE_POLICY = CmsFunction("consent", "policies", "get_active_policy")
    }
}
