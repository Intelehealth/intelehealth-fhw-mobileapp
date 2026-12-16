package org.intelehealth.cms.notifications.internal

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.notifications.api.NewAlert
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNotificationsModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val notifications = DefaultNotificationsModule(deps)
    private val principal = PrincipalId("10045-6")

    private val list = CmsFunction("notifications", "notifications", "list_notifications")
    private val alerts = CmsFunction("notifications", "alerts", "list_alerts")
    private val notify = CmsFunction("notifications", "alerts", "notify_alert")

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Test
    fun notificationsAreReadAndCached() =
        runTest {
            deps.client.answer(list, json("""[{"id": "N-1", "title": "Resolved", "is_read": false}]"""))

            val first = notifications.notifications(principal).toList().single()

            val item = (first as CmsResult.Success).value.single()
            assertEquals("Resolved", item.title)
            assertFalse(item.read)
            assertTrue(deps.cache.read("notifications.list", principal) != null)
        }

    @Test
    fun markingReadDropsTheCachedListSoAStaleOneIsNotShown() =
        runTest {
            deps.client.answer(list, json("""[{"id": "N-1", "is_read": false}]"""))
            notifications.notifications(principal).toList()

            notifications.markRead(principal, "N-1")
            deps.client.answer(list, CmsResult.Failure(CmsError.Network(null)))

            assertTrue(notifications.notifications(principal).toList().single() is CmsResult.Failure)
        }

    @Test
    fun alertsCanComeWrapped() =
        runTest {
            val response = """{"items": [{"id": "A-1", "alert_type": "BREACH", "acknowledged": true}]}"""
            deps.client.answer(alerts, json(response))

            val alert = (notifications.alerts(principal).toList().single() as CmsResult.Success).value.single()

            assertEquals("BREACH", alert.type)
            assertTrue(alert.acknowledged)
        }

    @Test
    fun notifyAlertReturnsTheNewId() =
        runTest {
            deps.client.answer(notify, json("""{"alert_id": "A-9"}"""))

            val id = notifications.notifyAlert(principal, NewAlert("BREACH", "Data exposed"))

            assertEquals("A-9", (id as CmsResult.Success).value)
            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals("BREACH", body["alert_type"]!!.jsonPrimitive.content)
        }

    @Test
    fun anEmptyAlertIsRefusedBeforeAnyCall() =
        runTest {
            assertTrue(notifications.notifyAlert(principal, NewAlert("BREACH", " ")) is CmsResult.Failure)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun aPrincipalAppCannotRaiseAlerts() =
        runTest {
            deps.auth.isGateway = false

            val result = notifications.notifyAlert(principal, NewAlert("BREACH", "Data exposed"))

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.client.calls.isEmpty())
        }
}
