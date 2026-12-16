package org.intelehealth.cms.directory.internal

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.cacheThenRefresh
import org.intelehealth.cms.core.listItems
import org.intelehealth.cms.directory.api.DirectoryModule
import org.intelehealth.cms.directory.api.Fiduciary
import org.intelehealth.cms.directory.api.Persona
import org.intelehealth.cms.directory.dto.FiduciaryDto
import org.intelehealth.cms.directory.dto.FiduciaryIdDto
import org.intelehealth.cms.directory.dto.PersonaDto

internal class DefaultDirectoryModule(
    private val deps: CoreDependencies,
) : DirectoryModule {
    override val id: ModuleId = ModuleId.DIRECTORY

    override fun fiduciaries(): Flow<CmsResult<List<Fiduciary>>> =
        deps.cacheThenRefresh("directory.fiduciaries", null, LIST_FIDUCIARIES, JsonObject(emptyMap())) { json ->
            decodeList(json, FiduciaryDto.serializer())?.mapNotNull { dto ->
                (dto.fiduciaryId ?: dto.id)?.let { Fiduciary(it, dto.name, dto.description) }
            }
        }

    override fun personas(fiduciaryId: String): Flow<CmsResult<List<Persona>>> {
        if (fiduciaryId.isBlank()) return flowOf(CmsResult.Failure(CmsError.PolicyViolation("no fiduciary id")))
        val body = CmsJson.json.encodeToJsonElement(FiduciaryIdDto.serializer(), FiduciaryIdDto(fiduciaryId))
        return deps.cacheThenRefresh("directory.personas.$fiduciaryId", null, LIST_PERSONAS, body) { json ->
            decodeList(json, PersonaDto.serializer())?.mapNotNull { dto ->
                (dto.personaId ?: dto.id)?.let { Persona(it, dto.name, dto.description) }
            }
        }
    }

    private companion object {
        // Public functions, no credential (paths inferred, open question B1).
        val LIST_FIDUCIARIES = CmsFunction("public", "directory", "list_active_fiduciaries")
        val LIST_PERSONAS = CmsFunction("public", "directory", "list_fiduciary_personas")
    }
}

private fun <D> decodeList(
    json: JsonElement,
    serializer: KSerializer<D>,
): List<D>? {
    val items = json.listItems(LIST_KEYS) ?: return null
    return try {
        CmsJson.json.decodeFromJsonElement(ListSerializer(serializer), items)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private val LIST_KEYS = listOf("fiduciaries", "personas", "items", "data", "results")
