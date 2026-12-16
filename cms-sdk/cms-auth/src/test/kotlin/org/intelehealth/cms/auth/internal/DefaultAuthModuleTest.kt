package org.intelehealth.cms.auth.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DefaultAuthModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val auth = DefaultAuthModule(deps)

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Before
    fun principalMode() {
        deps.auth.isGateway = false
        deps.auth.state.value = AuthState.SignedOut
    }

    @Test
    fun requestingACodeMovesToOtpSent() =
        runTest {
            val result = auth.requestOtp(" 10045-6 ")

            assertTrue(result is CmsResult.Success)
            assertEquals("10045-6", (deps.auth.state.value as AuthState.OtpSent).userId)
            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals("test-fiduciary", body["fiduciary_id"]!!.jsonPrimitive.content)
            assertTrue(
                deps.client.calls
                    .single()
                    .function.isPublic,
            )
        }

    @Test
    fun loginStoresTheToken() =
        runTest {
            deps.client.answer(DefaultAuthModule.LOGIN, json("""{"access_token": "t-1", "user_id": "10045-6"}"""))

            val principal = auth.login("10045-6", "482913")

            assertEquals(PrincipalId("10045-6"), (principal as CmsResult.Success).value)
            assertEquals("t-1", deps.auth.token)
            assertTrue(deps.auth.state.value is AuthState.SignedIn)
        }

    @Test
    fun aLoginWithoutATokenIsNotASignIn() =
        runTest {
            deps.client.answer(DefaultAuthModule.LOGIN, json("""{"status": "ok"}"""))

            assertTrue(auth.login("10045-6", "482913") is CmsResult.Failure)
            assertTrue(deps.auth.state.value is AuthState.SignedOut)
        }

    @Test
    fun aMalformedCodeIsRefusedBeforeAnyCall() =
        runTest {
            assertTrue(auth.login("10045-6", "12ab") is CmsResult.Failure)
            assertTrue(auth.login("10045-6", "123") is CmsResult.Failure)
            assertTrue(auth.requestOtp(" ") is CmsResult.Failure)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun aLockoutIsReturned() =
        runTest {
            deps.client.answer(DefaultAuthModule.LOGIN, CmsResult.Failure(CmsError.LockedOut(1_000L)))

            val result = auth.login("10045-6", "000000")

            assertTrue((result as CmsResult.Failure).error is CmsError.LockedOut)
        }

    @Test
    fun gatewayModeRefusesBecauseTheHostAppOwnsTheSession() =
        runTest {
            deps.auth.isGateway = true
            deps.auth.state.value = AuthState.Delegated

            val result = auth.requestOtp("10045-6")

            assertTrue((result as CmsResult.Failure).error is CmsError.ModuleUnavailable)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun signOutForgetsTheToken() =
        runTest {
            deps.client.answer(DefaultAuthModule.LOGIN, json("""{"token": "t-2"}"""))
            auth.login("10045-6", "482913")

            auth.signOut()

            assertEquals(null, deps.auth.token)
        }
}
