package org.intelehealth.jatayu.audiorecording.upload

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.intelehealth.jatayu.audiorecording.api.MobileTranscriptApi
import org.intelehealth.jatayu.audiorecording.api.NetworkWaiter
import org.intelehealth.jatayu.audiorecording.debug.JatayuLog
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Supplier

/**
 * Saves finished recordings to the admin panel (POST :3004/api/voicedoc/mobile/transcripts,
 * see [MobileTranscriptApi]).
 *
 * - Details only known while recording (patient, provider, account, start/stop time) are kept per
 *   recording through [onRecordingStarted] / [onRecordingEnded], so a result that arrives later
 *   (offline, after an app restart) still has them.
 * - Each result is queued in SharedPreferences ([enqueue]) and then sent. Without a JWT (not logged
 *   in yet) it stays queued; [flush] sends the queue again, e.g. when a recording starts.
 */
internal object AdminPanelUploader {

    /** Per-recording details (patient, provider, start/end time): session name -> JSON. */
    private const val RECORDING_PREFS = "voicedoc_recordings"
    /** Uploads not yet saved: session name -> request body. */
    private const val UPLOAD_PREFS = "voicedoc_pending_uploads"
    /** Waits between upload attempts (time offline doesn't count). */
    private val RETRY_DELAYS_MS = longArrayOf(10_000, 30_000, 60_000)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api = MobileTranscriptApi()
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private lateinit var appContext: Context
    private val networkWaiter by lazy { NetworkWaiter(appContext) }

    @Volatile
    private var baseUrl: Supplier<String?>? = null
    @Volatile
    private var jwt: Supplier<String?>? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val isReady get() = ::appContext.isInitialized

    /** Where to send and how to authenticate; read again on every send (they change at login). */
    fun configure(baseUrl: Supplier<String?>, jwt: Supplier<String?>) {
        this.baseUrl = baseUrl
        this.jwt = jwt
        flush()
    }

    // ---- recording details ----

    fun onRecordingStarted(
        sessionName: String,
        patientUuid: String?,
        providerId: String?,
        account: String?,
        language: String?,
        startedAt: Long,
    ) {
        if (!isReady) return
        saveRecordingInfo(
            sessionName,
            JSONObject()
                .put("patientUuid", patientUuid)
                .put("chwUuid", providerId)
                .put("account", account)
                .put("language", language)
                .put("startedAt", startedAt)
        )
    }

    fun onRecordingEnded(sessionName: String?) {
        if (!isReady || sessionName == null) return
        val info = recordingInfo(sessionName) ?: return
        saveRecordingInfo(sessionName, info.put("endedAt", System.currentTimeMillis()))
    }

    fun onRecordingCancelled(sessionName: String?) {
        if (!isReady || sessionName == null) return
        clearRecordingInfo(sessionName)
    }

    // ---- uploads ----

    /**
     * Builds the request for a finished recording, queues it and tries to send it.
     *
     * @param sessionName VoiceDoc session name ("<visitUuid>_<startMillis>")
     * @param sectionSummaryJson Jatayu section summary, as returned (without the patient summary)
     * @param rawResponse the full Jatayu result JSON
     * @param fallbackAccount VoiceDoc account to report if the start details are missing
     */
    fun enqueue(
        sessionName: String,
        visitUuid: String,
        transcript: String,
        sectionSummaryJson: String,
        visitSummary: String?,
        rawResponse: JSONObject,
        fallbackAccount: String?,
    ) {
        if (!isReady) return
        val info = recordingInfo(sessionName)
        if (info == null) JatayuLog.w { "VoiceDoc: no start details for $sessionName, patientUuid/chwUuid missing in upload" }
        val now = System.currentTimeMillis()
        val startedAt = info?.optLong("startedAt")?.takeIf { it > 0 }
            ?: sessionName.substringAfter('_', "").toLongOrNull() ?: now
        val endedAt = info?.optLong("endedAt")?.takeIf { it > 0 } ?: now
        val body = JSONObject()
            .put("visitUuid", visitUuid)
            .put("patientUuid", info?.optString("patientUuid").orEmpty())
            .put("chwUuid", info?.optString("chwUuid")?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("chunkId", "$visitUuid-1")
            .put("recordingName", sessionName)
            .put("jatayuAccount", info?.optString("account")?.takeIf { it.isNotBlank() } ?: fallbackAccount ?: JSONObject.NULL)
            .put("language", info?.optString("language")?.takeIf { it.isNotBlank() } ?: "auto")
            .put("status", if (transcript.isBlank()) "empty" else "done")
            .put("error", JSONObject.NULL)
            .put("startedAt", isoUtc(startedAt))
            .put("endedAt", isoUtc(endedAt))
            .put("transcript", transcript)
            .put("summary", parseJson(sectionSummaryJson) ?: JSONObject.NULL)
            .put("rawResponse", rawResponse)
            .put("visitSummary", visitSummary?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)

        uploadPrefs().edit().putString(sessionName, body.toString()).apply()
        clearRecordingInfo(sessionName)
        send(sessionName)
    }

    /** Turns on the Firebase fallback (see [FirebaseTranscriptStore]); null/blank turns it off. */
    fun configureFirebase(dbUrl: String?, rootPath: String?) {
        FirebaseTranscriptStore.configure(dbUrl, rootPath)
    }

    /** Sends every queued upload; while not logged in they just stay queued. */
    fun flush() {
        if (!isReady) return
        uploadPrefs().all.keys.forEach(::send)
    }

    /**
     * Sends one queued upload: waits for internet, retries a failed call [RETRY_DELAYS_MS].size
     * times, and removes it from the queue once saved. Stops at once (kept queued) without a
     * JWT or server URL.
     */
    private fun send(sessionName: String) {
        if (!inFlight.add(sessionName)) return
        scope.launch {
            try {
                for (attempt in 0..RETRY_DELAYS_MS.size) {
                    val json = uploadPrefs().getString(sessionName, null) ?: return@launch
                    val url = baseUrl?.get()?.takeIf { it.isNotBlank() }
                    val token = jwt?.get()?.takeIf { it.isNotBlank() }
                    logAuthState("upload $sessionName (attempt ${attempt + 1})", url, token)
                    if ((url == null || token == null) && !FirebaseTranscriptStore.isConfigured) {
                        JatayuLog.w { "VoiceDoc: not logged in yet, admin panel upload for $sessionName kept for later" }
                        return@launch
                    }
                    networkWaiter.awaitOnline()
                    // null = saved; otherwise why the API call failed.
                    val apiError: String? = if (url == null || token == null) {
                        "not called: ${if (url == null) "no server URL" else "no JWT"}"
                    } else {
                        runCatching { api.save(url, token, JSONObject(json)) }.fold(
                            onSuccess = {
                                JatayuLog.d { "VoiceDoc: transcript $sessionName saved to admin panel: $it" }
                                null
                            },
                            onFailure = {
                                JatayuLog.w(it) { "VoiceDoc: admin panel upload attempt ${attempt + 1} failed for $sessionName" }
                                it.message ?: it.toString()
                            },
                        )
                    }
                    if (apiError == null) {
                        uploadPrefs().edit().remove(sessionName).apply()
                        return@launch
                    }
                    // API failed: save to Firebase instead and finish. If Firebase fails too it
                    // stays queued for the next flush (app launch / recording start).
                    if (FirebaseTranscriptStore.isConfigured) {
                        if (FirebaseTranscriptStore.save(sessionName, JSONObject(json), apiError)) {
                            uploadPrefs().edit().remove(sessionName).apply()
                        } else {
                            JatayuLog.e { "VoiceDoc: admin panel and Firebase both failed for $sessionName, kept for the next flush" }
                        }
                        return@launch
                    }
                    if (attempt < RETRY_DELAYS_MS.size) delay(RETRY_DELAYS_MS[attempt])
                }
                JatayuLog.e { "VoiceDoc: admin panel upload for $sessionName failed, kept for the next flush" }
            } finally {
                inFlight.remove(sessionName)
            }
        }
    }

    // ---- storage ----

    private fun uploadPrefs() = appContext.getSharedPreferences(UPLOAD_PREFS, Context.MODE_PRIVATE)

    private fun recordingPrefs() = appContext.getSharedPreferences(RECORDING_PREFS, Context.MODE_PRIVATE)

    private fun saveRecordingInfo(sessionName: String, info: JSONObject) {
        recordingPrefs().edit().putString(sessionName, info.toString()).apply()
    }

    private fun recordingInfo(sessionName: String): JSONObject? =
        recordingPrefs().getString(sessionName, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun clearRecordingInfo(sessionName: String) {
        recordingPrefs().edit().remove(sessionName).apply()
    }

    /**
     * Debug log: is the admin-panel URL / JWT available right now (the token itself is never logged).
     */
    fun logAuthState(
        reason: String,
        url: String? = baseUrl?.get()?.takeIf { it.isNotBlank() },
        token: String? = jwt?.get()?.takeIf { it.isNotBlank() },
    ) {
        JatayuLog.d(
            "Admin panel auth check - $reason",
            "configured=${jwt != null}, baseUrl=${url ?: "MISSING"}, ${describeJwt(token)}"
        )
    }

    /**
     * Says whether a JWT is there and when it expires, without the token itself
     * (only its length and the non-secret "exp" claim are logged).
     */
    private fun describeJwt(token: String?): String {
        if (token == null) return "jwt=MISSING"
        val exp = runCatching {
            val payload = token.split('.')[1]
            val json = String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING))
            JSONObject(json).optLong("exp", 0L)
        }.getOrDefault(0L)
        if (exp <= 0) return "jwt=present (length ${token.length}, no readable exp)"
        val expired = exp * 1000 < System.currentTimeMillis()
        return "jwt=present (length ${token.length}, exp=${isoUtc(exp * 1000)}, ${if (expired) "EXPIRED" else "valid"})"
    }

    private fun isoUtc(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(millis))

    private fun parseJson(json: String?): Any? =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { JSONTokener(it).nextValue() }.getOrNull() }
}
