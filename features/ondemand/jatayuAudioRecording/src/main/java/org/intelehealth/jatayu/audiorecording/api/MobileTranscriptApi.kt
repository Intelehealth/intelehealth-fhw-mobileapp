package org.intelehealth.jatayu.audiorecording.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.intelehealth.jatayu.audiorecording.debug.JatayuLog
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * POST <server>:3004/api/voicedoc/mobile/transcripts - saves a finished mobile recording
 * (transcript, summary, raw Jatayu response) so it shows in the admin panel.
 * Authenticated with the same auth-gateway JWT the app uses for its other node APIs.
 * 201 = new record, 200 = existing record (same chunkId) updated.
 */
internal class MobileTranscriptApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .build(),
) {

    /** Returns the response body; throws on a non-2xx answer or a network error. */
    suspend fun save(baseUrl: String, jwt: String, body: JSONObject): String = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/api/voicedoc/mobile/transcripts"
        val json = body.toString()
        JatayuLog.d("Admin panel request POST $url", json)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .header("Content-Type", "application/json")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            JatayuLog.d("Admin panel response HTTP ${response.code}", text)
            if (!response.isSuccessful) throw IOException("mobile/transcripts failed: HTTP ${response.code}, body: $text")
            text
        }
    }
}
