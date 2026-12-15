package org.intelehealth.cms.policy.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultPolicyModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val module = DefaultPolicyModule(deps)
    private val getActivePolicy = CmsFunction("consent", "policies", "get_active_policy")

    private fun policyJson(version: String): CmsResult<JsonElement> =
        CmsResult.Success(
            CmsJson.json.parseToJsonElement(
                """
                {"policy_id": "policy-1", "policy_version": "$version", "extra": true,
                 "purposes": [
                   {"purpose_id": "treatment", "name": "Treatment", "required": true, "data_point_id": "dp-1"},
                   {"purpose_id": "research", "name": "Research", "required": false}
                 ]}
                """.trimIndent(),
            ),
        )

    @Test
    fun fetchesTheActivePolicyAndIgnoresUnknownFields() =
        runTest {
            deps.client.answer(getActivePolicy, policyJson("3"))

            val policy = (module.activePolicy() as CmsResult.Success).value

            assertEquals("3", policy.version)
            assertTrue(policy.purpose(PurposeId("treatment"))!!.required)
            assertEquals(false, policy.purpose(PurposeId("research"))!!.required)
            assertEquals("dp-1", policy.purpose(PurposeId("treatment"))!!.dataPointId)
        }

    @Test
    fun aPolicyWithMissingOrEmptyPurposesIsRefused() =
        runTest {
            val shapes =
                listOf(
                    """{"policy_id": "p", "policy_version": "3", "purpose_list": []}""",
                    """{"policy_id": "p", "policy_version": "3", "purposes": []}""",
                    """{"policy_id": "p", "policy_version": "3", "purposes": [{"purpose_id": "t", "name": "T"}]}""",
                )
            shapes.forEach { shape ->
                deps.client.answer(getActivePolicy, CmsResult.Success(CmsJson.json.parseToJsonElement(shape)))

                assertTrue(shape, module.activePolicy(refresh = true) is CmsResult.Failure)
            }
            assertNull(module.cachedPolicy())
        }

    @Test
    fun offlineFallsBackToTheLastPolicyFetched() =
        runTest {
            deps.client.answer(getActivePolicy, policyJson("3"))
            module.activePolicy()
            deps.client.answer(getActivePolicy, CmsResult.Failure(CmsError.Network(null)))

            val policy = (module.activePolicy(refresh = true) as CmsResult.Success).value

            assertEquals("3", policy.version)
        }

    @Test
    fun offlineWithNothingCachedFails() =
        runTest {
            deps.client.answer(getActivePolicy, CmsResult.Failure(CmsError.Network(null)))

            assertTrue(module.activePolicy() is CmsResult.Failure)
            assertNull(module.cachedPolicy())
        }

    @Test
    fun aPermanentErrorIsNotHiddenByTheCache() =
        runTest {
            deps.client.answer(getActivePolicy, policyJson("3"))
            module.activePolicy()
            deps.client.answer(getActivePolicy, CmsResult.Failure(CmsError.NotFound))

            assertTrue(module.activePolicy(refresh = true) is CmsResult.Failure)
        }

    @Test
    fun byDefaultTheCachedCopyIsUsedWithoutACall() =
        runTest {
            deps.client.answer(getActivePolicy, policyJson("3"))
            module.activePolicy()
            deps.client.answer(getActivePolicy, policyJson("4"))

            val policy = (module.activePolicy() as CmsResult.Success).value

            assertEquals("3", policy.version)
            assertEquals(1, deps.client.calls.size)
        }

    @Test
    fun refreshAsksTheCmsEvenWithACachedCopy() =
        runTest {
            deps.client.answer(getActivePolicy, policyJson("3"))
            module.activePolicy()
            deps.client.answer(getActivePolicy, policyJson("4"))

            val policy = (module.activePolicy(refresh = true) as CmsResult.Success).value

            assertEquals("4", policy.version)
            assertEquals("4", module.cachedPolicy()?.version)
        }

    @Test
    fun anUnreadableResponseIsAnError() =
        runTest {
            deps.client.answer(getActivePolicy, CmsResult.Success(JsonPrimitive("nope")))

            assertTrue(module.activePolicy() is CmsResult.Failure)
        }
}
