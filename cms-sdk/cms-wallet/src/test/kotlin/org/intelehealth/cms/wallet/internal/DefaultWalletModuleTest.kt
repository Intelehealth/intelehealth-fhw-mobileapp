package org.intelehealth.cms.wallet.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultWalletModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val wallet = DefaultWalletModule(deps)
    private val principal = PrincipalId("10045-6")

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Test
    fun refusedOutsideGatewayModeBecauseItNeedsTheApiKeyScope() =
        runTest {
            deps.auth.isGateway = false
            deps.auth.state.value = AuthState.SignedIn(principal)

            val result = wallet.consentDetails(principal)

            assertTrue((result as CmsResult.Failure).error is CmsError.ModuleUnavailable)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun consentDetailsSendTheAction() =
        runTest {
            val response = """{"consents": [{"purpose_id": "research", "status": "GRANTED"}]}"""
            deps.client.answer(DefaultWalletModule.SYNC, json(response))

            val consents = (wallet.consentDetails(principal) as CmsResult.Success).value

            assertEquals(PurposeId("research"), consents.single().purposeId)
            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals("GET_CONSENT_DETAILS", body["action"]!!.jsonPrimitive.content)
            assertEquals("10045-6", body["user_id"]!!.jsonPrimitive.content)
        }

    @Test
    fun policyPurposesBecomeCorePurposes() =
        runTest {
            val response = """{"purposes": [{"purpose_id": "treatment", "name": "Treatment", "required": true}]}"""
            deps.client.answer(DefaultWalletModule.SYNC, json(response))

            val purpose = (wallet.policyPurposes(principal) as CmsResult.Success).value.single()

            assertTrue(purpose.required)
            assertEquals("Treatment", purpose.name)
        }

    @Test
    fun grantAndRevokeAreQueuedWithTheTimeOfTheDecision() =
        runTest {
            wallet.grant(principal, listOf(PurposeId("research")))
            wallet.revoke(principal, PurposeId("sms"))

            val (grant, revoke) = deps.outbox.items
            assertEquals("GRANT_CONSENT", grant.body["action"]!!.jsonPrimitive.content)
            assertEquals(
                "research",
                grant.body["purpose_ids"]!!
                    .jsonArray
                    .single()
                    .jsonPrimitive.content,
            )
            assertEquals("REVOKE_PURPOSE", revoke.body["action"]!!.jsonPrimitive.content)
            assertEquals("sms", revoke.body["purpose_id"]!!.jsonPrimitive.content)
            assertTrue(revoke.body.containsKey("timestamp_updated"))
        }

    @Test
    fun grantingNothingIsRefused() =
        runTest {
            assertTrue(wallet.grant(principal, emptyList()) is CmsResult.Failure)
            assertTrue(deps.outbox.items.isEmpty())
        }

    @Test
    fun globalErasureWipesThePhone() =
        runTest {
            deps.cache.write("k", principal, buildJsonObject { put("x", 1) })
            deps.client.answer(DefaultWalletModule.SYNC, json("""{"request_id": "GE-1"}"""))

            val id = wallet.globalErasure(principal)

            assertEquals("GE-1", (id as CmsResult.Success).value)
            assertNull(deps.cache.read("k", principal))
            assertEquals("GE-1", (deps.events.emitted.single() as CmsEvent.PrincipalDataErased).requestId)
        }
}
