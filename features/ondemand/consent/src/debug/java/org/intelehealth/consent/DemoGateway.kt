package org.intelehealth.consent

import android.util.Log
import kotlinx.coroutines.delay
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.HttpResponse
import java.util.UUID

/**
 * Debug builds only: answers the SDK's calls on the phone, so the consent screens can be
 * tested before the backend gateway exists (open question B20). Release builds get the
 * stub in src/release, which returns null, so this class is never in a release APK.
 *
 * Nothing is sent anywhere: the policy is a fixed sample, consent ids are made up and
 * audio "uploads" are accepted and dropped.
 */
internal fun demoHttpEngine(): HttpEngine? = DemoGateway()

private class DemoGateway : HttpEngine {
    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResponse {
        delay(LATENCY_MS)
        val name = url.substringAfterLast('/')
        Log.d(TAG, "POST $name")
        return when (name) {
            "get_active_policy" -> ok(POLICY)
            "record_consent", "record_parent_consent" ->
                ok("""{"consent_id":"DEMO-${UUID.randomUUID()}","status":"ACTIVE"}""")
            "upload_url" ->
                ok("""{"upload_url":"https://demo-uploads.example.invalid/${UUID.randomUUID()}","headers":{}}""")
            else -> ok("{}")
        }
    }

    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse = HttpResponse(NOT_FOUND, emptyMap(), "")

    override suspend fun put(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): HttpResponse {
        delay(LATENCY_MS)
        Log.d(TAG, "PUT audio, ${body.size} bytes (dropped)")
        return ok("")
    }

    private fun ok(json: String) = HttpResponse(OK, emptyMap(), json)

    private companion object {
        const val TAG = "CmsDemoGateway"
        const val LATENCY_MS = 400L
        const val OK = 200
        const val NOT_FOUND = 404

        val POLICY =
            """
            {"policy_id":"DEMO-POLICY","policy_version":"demo-1","purposes":[
              {"purpose_id":"TREATMENT","name":"Treatment","required":true,
               "description":"Use your health details to treat you at this visit."},
              {"purpose_id":"TELECONSULTATION","name":"Teleconsultation","required":true,
               "description":"Share your health details with a remote doctor."},
              {"purpose_id":"RESEARCH","name":"Research","required":false,
               "description":"Use your details, without your name, for health research."},
              {"purpose_id":"SMS_REMINDERS","name":"SMS reminders","required":false,
               "description":"Send you follow-up reminders by SMS."}
            ]}
            """.trimIndent()
    }
}
