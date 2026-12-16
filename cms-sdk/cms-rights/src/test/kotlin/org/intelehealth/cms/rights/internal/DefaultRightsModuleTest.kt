package org.intelehealth.cms.rights.internal

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.rights.api.Correction
import org.intelehealth.cms.rights.api.Nominee
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultRightsModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val rights = DefaultRightsModule(deps)
    private val principal = PrincipalId("10045-6")

    private val erasure = CmsFunction("rights", "erasure", "erasure_request")
    private val listCorrections = CmsFunction("rights", "corrections", "list_corrections")
    private val createNomination = CmsFunction("rights", "nominations", "create_nomination")

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Test
    fun anAcceptedErasureWipesThePrincipalsDataOnThePhone() =
        runTest {
            deps.cache.write("rights.list_corrections", principal, buildJsonObject { put("x", 1) })
            val withdraw = CmsFunction("consent", "consents", "withdraw_consent")
            deps.outbox.enqueue(withdraw, JsonObject(emptyMap()), principal)
            deps.client.answer(erasure, json("""{"request_id": "ER-1", "status": "PENDING"}"""))

            val request = (rights.requestErasure(principal, "  ") as CmsResult.Success).value

            assertEquals("ER-1", request.requestId)
            // The patient's withdrawals were sent before the erasure request; the rest is discarded.
            assertEquals(listOf(principal), deps.withdrawalSends)
            assertNull(deps.cache.read("rights.list_corrections", principal))
            assertTrue(deps.outbox.items.isEmpty())
            assertEquals(principal, (deps.events.emitted.single() as CmsEvent.PrincipalDataErased).principal)
            assertNull(
                (
                    deps.client.calls
                        .single()
                        .body as JsonObject
                )["reason"],
            )
        }

    @Test
    fun aRefusedErasureKeepsEverything() =
        runTest {
            deps.cache.write("k", principal, buildJsonObject { put("x", 1) })
            deps.client.answer(erasure, CmsResult.Failure(CmsError.Forbidden))

            assertTrue(rights.requestErasure(principal, null) is CmsResult.Failure)
            // Withdrawals still go first: they stand even when the erasure is refused.
            assertEquals(listOf(principal), deps.withdrawalSends)
            assertTrue(deps.cache.read("k", principal) != null)
            assertTrue(deps.events.emitted.isEmpty())
        }

    @Test
    fun noErasureIsRequestedWhileAWithdrawalMustWait() =
        runTest {
            deps.cache.write("k", principal, buildJsonObject { put("x", 1) })
            deps.withdrawalsWaiting = CmsError.Network(null)

            val result = rights.requestErasure(principal, null)

            // The erasure would discard the unsent withdrawal, so it waits too.
            assertTrue((result as CmsResult.Failure).error is CmsError.Network)
            assertTrue(deps.client.calls.isEmpty())
            assertTrue(deps.cache.read("k", principal) != null)
        }

    @Test
    fun aResponseWithoutAnIdIsUnreadable() =
        runTest {
            deps.client.answer(createNomination, json("""{"status": "OK"}"""))

            val result = rights.nominate(principal, Nominee("Asha", "SPOUSE", null))

            assertTrue((result as CmsResult.Failure).error is CmsError.Other)
        }

    @Test
    fun incompleteRequestsAreRefusedBeforeAnyCall() =
        runTest {
            assertTrue(rights.requestCorrection(principal, Correction("name", " ")) is CmsResult.Failure)
            assertTrue(rights.nominate(principal, Nominee(" ", "SPOUSE", null)) is CmsResult.Failure)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun aCorrectionSendsOnlyTheApiKeys() =
        runTest {
            rights.requestCorrection(principal, Correction("phone", "9876543210", "Typo"))

            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals(setOf("user_id", "field_name", "corrected_value", "reason"), body.keys)
            assertEquals("9876543210", body["corrected_value"]!!.jsonPrimitive.content)
        }

    @Test
    fun listsServeTheCacheThenTheFreshCopy() =
        runTest {
            deps.client.answer(listCorrections, json("""{"items": [{"id": "C-1", "status": "OPEN"}]}"""))
            rights.corrections(principal).toList()
            deps.client.answer(listCorrections, json("""[{"id": "C-1", "status": "DONE"}, {"id": "C-2"}]"""))

            val emitted = rights.corrections(principal).toList().map { (it as CmsResult.Success).value }

            assertEquals(listOf("OPEN"), emitted[0].map { it.status })
            assertEquals(listOf("C-1", "C-2"), emitted[1].map { it.id })
        }

    @Test
    fun offlineAfterACachedListKeepsTheCache() =
        runTest {
            deps.client.answer(listCorrections, json("""[{"id": "C-1", "status": "OPEN"}]"""))
            rights.corrections(principal).toList()
            deps.client.answer(listCorrections, CmsResult.Failure(CmsError.Network(null)))

            val emitted = rights.corrections(principal).toList()

            assertEquals(1, emitted.size)
            assertTrue(emitted.single() is CmsResult.Success)
        }

    @Test
    fun offlineWithNothingCachedFails() =
        runTest {
            deps.client.answer(listCorrections, CmsResult.Failure(CmsError.Network(null)))

            assertTrue(rights.corrections(principal).toList().single() is CmsResult.Failure)
        }
}
