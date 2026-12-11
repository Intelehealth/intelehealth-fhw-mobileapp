package org.intelehealth.cms.core.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.intelehealth.cms.core.AuditEvent
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CallInterceptor
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.internal.auth.DefaultAuthManager
import org.intelehealth.cms.core.internal.network.DirectTransport
import org.intelehealth.cms.core.internal.network.GatewayTransport
import org.intelehealth.cms.core.internal.network.RealCmsFunctionClient
import org.intelehealth.cms.core.internal.network.Transport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RealCmsFunctionClientTest {
    private val clock = FakeClock()
    private val http = FakeHttpEngine()
    private val store = MemorySecureStore()
    private val events = RecordingEvents()
    private val auth = DefaultAuthManager(store, clock, AuthMode.Principal, events)
    private val audits = mutableListOf<AuditEvent>()
    private val consent = CmsFunction("consent", "consents", "record_consent")
    private val body = JsonObject(mapOf("user_id" to JsonPrimitive("P1")))

    private fun client(
        transport: Transport = DirectTransport("https://cms.test/", auth),
        interceptors: List<CallInterceptor> = emptyList(),
    ) = RealCmsFunctionClient(transport, { http }, interceptors, auth, { audits += it }, clock) { 900 }

    @Test
    fun sendsBearerTokenIdempotencyKeyAndParsesBody() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.reply(200, """{"consent_id":"C1"}""")

            val result = client().call(consent, body, idempotencyKey = "k-1")

            assertEquals("\"C1\"", (result as CmsResult.Success).value.jsonObject["consent_id"].toString())
            val sent = http.requests.single()
            assertEquals("https://cms.test/api/v1/consent/consents/record_consent", sent.url)
            assertEquals("Bearer tok", sent.headers["Authorization"])
            assertEquals("k-1", sent.headers["Idempotency-Key"])
            assertEquals("ok", audits.single().outcome)
        }

    @Test
    fun withoutTokenFailsBeforeCalling() =
        runTest {
            val result = client().call(consent, body)
            assertTrue((result as CmsResult.Failure).error is CmsError.Unauthenticated)
            assertTrue(http.requests.isEmpty())
        }

    @Test
    fun gatewayAddsHostSessionAndNoBearer() =
        runTest {
            http.reply(200, "{}")
            client(
                GatewayTransport("https://emr.test", { mapOf("Authorization" to "Session abc") }),
            ).call(consent, body)
            assertEquals("https://emr.test/api/v1/consent/consents/record_consent", http.requests.single().url)
            assertEquals("Session abc", http.requests.single().headers["Authorization"])
        }

    @Test
    fun unauthorizedSignsOut() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.reply(401)
            client().call(consent, body)
            assertTrue(auth.state.value is AuthState.SignedOut)
            assertEquals(null, auth.bearerToken())
        }

    @Test
    fun lockoutBlocksFurtherCallsUntilItEnds() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.reply(429, headers = mapOf("retry-after" to "60"))
            client().call(consent, body)

            val blocked = client().call(consent, body)
            assertTrue((blocked as CmsResult.Failure).error is CmsError.LockedOut)
            assertEquals(1, http.requests.size)

            clock.now += 61_000
            http.reply(200, "{}")
            assertTrue(client().call(consent, body) is CmsResult.Success)
        }

    @Test
    fun ioExceptionIsARetryableNetworkError() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.fail(IOException("offline"))
            val error = (client().call(consent, body) as CmsResult.Failure).error
            assertTrue(error is CmsError.Network && error.isRetryable)
            assertEquals("network", audits.single().outcome)
        }

    @Test
    fun interceptorsRunInOrderAndCanShortCircuit() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.reply(200, "{}")
            val addHeader = CallInterceptor { chain -> chain.proceed(chain.request.withHeader("X-Trace", "t1")) }
            client(interceptors = listOf(addHeader)).call(consent, body)
            assertEquals("t1", http.requests.single().headers["X-Trace"])

            val refuse = CallInterceptor { CmsResult.Failure(CmsError.PolicyViolation("blocked")) }
            assertFalse(client(interceptors = listOf(refuse)).call(consent, body) is CmsResult.Success)
            assertEquals(1, http.requests.size)
        }

    @Test
    fun unparseableSuccessBodyIsAnError() =
        runTest {
            auth.onSignedIn(PrincipalId("P1"), "tok")
            http.reply(200, "not json{")
            assertTrue((client().call(consent, body) as CmsResult.Failure).error is CmsError.Other)
        }
}
