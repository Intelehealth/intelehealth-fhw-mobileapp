package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WithdrawalsTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val withdrawals = Withdrawals(deps)
    private val principal = PrincipalId("10045-6")
    private val research = Purpose(PurposeId("research"), "Research", null, required = false, dataPointId = "dp-9")

    @Test
    fun withdrawingIsQueuedWithTheTimeOfTheDecision() =
        runTest {
            val ticket = withdrawals.withdraw(principal, listOf(research), " No longer wish to share ")

            assertTrue(ticket is CmsResult.Success)
            val item = deps.outbox.items.single()
            assertEquals(Withdrawals.WITHDRAW, item.function)
            assertEquals(principal, item.principal)
            assertEquals("10045-6", item.body["user_id"]!!.jsonPrimitive.content)
            assertEquals(
                "research",
                item.body["purpose_ids"]!!
                    .jsonArray
                    .single()
                    .jsonPrimitive.content,
            )
            assertEquals(
                "dp-9",
                item.body["data_point_ids"]!!
                    .jsonArray
                    .single()
                    .jsonPrimitive.content,
            )
            assertEquals("No longer wish to share", item.body["reason"]!!.jsonPrimitive.content)
            assertEquals(JsonPrimitive(false), item.body["withdraw_all"])
            assertTrue(
                item.body["timestamp_updated"]!!
                    .jsonPrimitive.content
                    .endsWith("Z"),
            )
        }

    @Test
    fun withdrawingNothingIsRefusedSoItCanNeverMeanEverything() =
        runTest {
            val result = withdrawals.withdraw(principal, emptyList(), null)

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.outbox.items.isEmpty())
        }

    @Test
    fun withdrawAllSaysSoExplicitly() =
        runTest {
            withdrawals.withdrawAll(principal, null)

            val body =
                deps.outbox.items
                    .single()
                    .body
            assertEquals(JsonPrimitive(true), body["withdraw_all"])
            assertNull(body["purpose_ids"])
            assertNull(body["reason"])
        }

    @Test
    fun implicationsAreReadFromStringsOrObjects() =
        runTest {
            val response =
                """
                {"implications": ["SMS reminders stop",
                  {"purpose_id": "research", "description": "Data leaves the study"}, 3]}
                """.trimIndent()
            val parsed = CmsJson.json.parseToJsonElement(response)
            deps.client.answer(Withdrawals.GET_IMPLICATIONS, CmsResult.Success(parsed))

            val result = withdrawals.withdrawalImplications(principal, listOf(research))
            val items = (result as CmsResult.Success).value.items

            assertEquals(listOf("SMS reminders stop", "Data leaves the study"), items.map { it.text })
            assertNull(items[0].purposeId)
            assertEquals(PurposeId("research"), items[1].purposeId)
        }

    @Test
    fun anImplicationsErrorIsReturned() =
        runTest {
            deps.client.answer(Withdrawals.GET_IMPLICATIONS, CmsResult.Failure(CmsError.Network(null)))

            assertTrue(withdrawals.withdrawalImplications(principal, emptyList()) is CmsResult.Failure)
        }
}
