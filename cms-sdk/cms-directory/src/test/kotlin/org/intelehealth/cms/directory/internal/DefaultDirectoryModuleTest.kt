package org.intelehealth.cms.directory.internal

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDirectoryModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val directory = DefaultDirectoryModule(deps)

    private val fiduciaries = CmsFunction("public", "directory", "list_active_fiduciaries")
    private val personas = CmsFunction("public", "directory", "list_fiduciary_personas")

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Test
    fun fiduciariesAreReadAndEntriesWithoutAnIdSkipped() =
        runTest {
            val response = """{"fiduciaries": [{"fiduciary_id": "F-1", "name": "Intelehealth"}, {"name": "?"}]}"""
            deps.client.answer(fiduciaries, json(response))

            val list = (directory.fiduciaries().toList().single() as CmsResult.Success).value

            assertEquals(listOf("F-1"), list.map { it.id })
            assertTrue(
                deps.client.calls
                    .single()
                    .function.isPublic,
            )
        }

    @Test
    fun fiduciariesWorkOfflineOnceCached() =
        runTest {
            deps.client.answer(fiduciaries, json("""[{"id": "F-1", "name": "Intelehealth"}]"""))
            directory.fiduciaries().toList()
            deps.client.answer(fiduciaries, CmsResult.Failure(CmsError.Network(null)))

            val emitted = directory.fiduciaries().toList()

            assertEquals("Intelehealth", (emitted.single() as CmsResult.Success).value.single().name)
        }

    @Test
    fun personasAreAskedForPerFiduciary() =
        runTest {
            deps.client.answer(personas, json("""{"personas": [{"persona_id": "P-1", "name": "Patient"}]}"""))

            val list = (directory.personas("F-1").toList().single() as CmsResult.Success).value

            assertEquals("Patient", list.single().name)
            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals("F-1", body["fiduciary_id"]!!.jsonPrimitive.content)
        }

    @Test
    fun aBlankFiduciaryIsRefused() =
        runTest {
            assertTrue(directory.personas(" ").toList().single() is CmsResult.Failure)
            assertTrue(deps.client.calls.isEmpty())
        }
}
