// LocalBroadcastManager is deprecated but still works, and it's what NAS uses for in-app events.
@file:Suppress("DEPRECATION")

package org.intelehealth.jatayu.audiorecording

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.jatayu.voicedoc.sdk.FinalizeResult
import com.jatayu.voicedoc.sdk.RecordingStatus
import com.jatayu.voicedoc.sdk.SessionParams
import com.jatayu.voicedoc.sdk.VoiceDoc
import com.jatayu.voicedoc.sdk.VoiceDocEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.intelehealth.jatayu.audiorecording.api.NetworkWaiter
import org.intelehealth.jatayu.audiorecording.api.PatientVisitSummaryApi
import org.intelehealth.jatayu.audiorecording.auth.VoiceDocTokenProvider
import org.intelehealth.jatayu.audiorecording.debug.JatayuLog
import org.intelehealth.jatayu.audiorecording.session.SessionNames
import org.intelehealth.jatayu.audiorecording.upload.AdminPanelUploader
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.function.Supplier

/**
 * Records the consultation for one visit through the VoiceDoc SDK: started when a new visit
 * begins, stopped once the visit has been created.
 *
 * Calls return immediately and run in an app-wide scope, because stop() keeps working
 * (finalising chunks, fetching the summary) after the visit screen has finished. The lock keeps
 * init/start/stop/cancel in call order, so a quick stop can't overtake a start that is still
 * signing in.
 *
 * Each VoiceDoc session is named "<keyed hash of visitUuid>_<random>" (see [SessionNames]), so
 * Jatayu never sees the visit UUID. The phone matches a result arriving later (a recording
 * finished offline, or after an app restart) back to its visit, and a visit can be recorded
 * more than once.
 *
 * Results are announced in-app through LocalBroadcastManager as [ACTION_RESULT_CAPTURED], as soon
 * as VoiceDoc returns the transcript and section summary. The patient visit summary
 * (FinalizeResult.shortSummary) is inside the section summary JSON as [KEY_SHORT_SUMMARY].
 * ([ACTION_PATIENT_SUMMARY_CAPTURED] is no longer sent.)
 *
 * A visit is "pending" from [stopForVisit] until the app reports the result saved through
 * [onResultSaved] (which announces [ACTION_RESULT_SAVED]), so the visit upload can wait for it.
 * Kept in SharedPreferences, so it survives an app restart.
 */
object VisitVoiceRecorder {

    const val ACTION_RESULT_CAPTURED = "org.intelehealth.jatayu.audiorecording.RESULT_CAPTURED"
    const val ACTION_PATIENT_SUMMARY_CAPTURED = "org.intelehealth.jatayu.audiorecording.PATIENT_SUMMARY_CAPTURED"
    /** The app saved the result of [EXTRA_VISIT_UUID] to its DB; see [onResultSaved]. */
    const val ACTION_RESULT_SAVED = "org.intelehealth.jatayu.audiorecording.RESULT_SAVED"

    /** NAS visit UUID the recording belongs to. Both actions. */
    const val EXTRA_VISIT_UUID = "visitUuid"
    /** VoiceDoc session name ("<keyed hash of visitUuid>_<random>", see [SessionNames]). Both actions. */
    const val EXTRA_SESSION_NAME = "sessionName"
    const val EXTRA_SESSION_ID = "sessionId"
    const val EXTRA_TRANSCRIPT = "transcript"
    /**
     * Section summary as a JSON object string, e.g. {"Vitals":[...],"Family History":[...]},
     * with the patient visit summary under [KEY_SHORT_SUMMARY] when VoiceDoc returned one.
     */
    const val EXTRA_SUMMARY_JSON = "summaryJson"
    /** Key of the patient visit summary (FinalizeResult.shortSummary) inside [EXTRA_SUMMARY_JSON]. */
    const val KEY_SHORT_SUMMARY = "patientSummary"
    /** Same as [EXTRA_SUMMARY_JSON] in the consultation's original language. */
    const val EXTRA_ORIGINAL_LANG_SUMMARY_JSON = "originalLangSummaryJson"
    /** Patient visit summary (FinalizeResult.shortSummary). */
    const val EXTRA_PATIENT_SUMMARY_JSON = "patientSummaryJson"

    /**
     * Appendix A (I02 doc) sections VoiceDoc should fill from the conversation. metadata,
     * doctorInfo and patientInfo come from NAS itself, so they aren't requested.
     */
    private val SUMMARY_FIELDS = listOf(
        "patientPresentation",
        "medications",
        "systemicReview",
        "specializedHistory",
        "physicalExamination",
    )

    private const val PENDING_PREFS = "voicedoc_pending_results"
    /** A result not saved within this long after stop is treated as not coming (no more waiting). */
    private const val PENDING_MAX_AGE_MS = 30 * 60 * 1000L

    /**
     * Waits between /api/patient-visit-summary attempts: the patient summary may not be ready
     * the moment the VoiceDoc result arrives. 7 online attempts over ~6 minutes, then give up.
     * Time spent offline doesn't count: the retry waits for internet first.
     */
    private val PATIENT_SUMMARY_RETRY_DELAYS_MS = longArrayOf(10_000, 20_000, 40_000, 60_000, 120_000, 120_000)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private val tokenProvider = VoiceDocTokenProvider()
    private val patientSummaryApi = PatientVisitSummaryApi(tokenProvider)
    private lateinit var appContext: Context
    private val networkWaiter by lazy { NetworkWaiter(appContext) }

    @Volatile
    private var activeVisitUuid: String? = null

    /** VoiceDoc session name of the recording in progress. */
    @Volatile
    private var activeSessionName: String? = null

    /** Set when the SDK reports SessionExpired: a fresh sign-in was already tried and rejected. */
    @Volatile
    private var signInRejected = false

    /** True once [init] has run, i.e. VoiceDoc recording is switched on for this build. */
    @JvmStatic
    fun isEnabled(): Boolean = VoiceDoc.isInitialized

    /** Runtime permissions to request before [startForVisit]. */
    @JvmStatic
    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }

    /**
     * Switches the SDK on. Call once from Application.onCreate, so chunks left over from an
     * earlier run are retried right away and background results are never missed.
     *
     * @param smallIcon icon for the ongoing-recording notification
     * @param providerId logged-in provider, if any; their VoiceDoc account is providerId + suffix
     */
    @JvmStatic
    fun init(context: Context, @DrawableRes smallIcon: Int, providerId: String?) {
        if (VoiceDoc.isInitialized) return
        appContext = context.applicationContext
        AdminPanelUploader.init(appContext)
        tokenProvider.setProviderId(providerId)
        VoiceDocSetup.initialize(context, smallIcon, tokenProvider)
        scope.launch {
            VoiceDoc.events.collect { event ->
                when (event) {
                    is VoiceDocEvent.SessionCompleted -> onResult(event.result)
                    is VoiceDocEvent.SessionExpired -> {
                        // The SDK already called refreshAccessToken() and that token was rejected
                        // too, so retrying now would only repeat the 401. Retried after the next
                        // successful sign-in (see retryAfterSignIn).
                        signInRejected = true
                        JatayuLog.e { "VoiceDoc: session expired, refreshed token was rejected too" }
                    }
                    is VoiceDocEvent.CaptureProblem ->
                        JatayuLog.w { "VoiceDoc: capture problem in ${event.sessionId}: ${event.message}" }
                    else -> Unit
                }
            }
        }
        scope.launch { lock.withLock { finishInterruptedSessions() } }
    }

    /**
     * Starts recording for [visitUuid]. The SDK signs in through [VoiceDocTokenProvider] as part
     * of this. Does nothing when [init] hasn't run (VoiceDoc isn't enabled for this build).
     *
     * @param language app language code, e.g. "en" or "hi"
     */
    @JvmStatic
    fun startForVisit(context: Context, providerId: String, visitUuid: String, patientUuid: String?, language: String) {
        if (!VoiceDoc.isInitialized) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            JatayuLog.w { "VoiceDoc: no RECORD_AUDIO permission, visit $visitUuid not recorded" }
            return
        }
        scope.launch {
            lock.withLock {
                tokenProvider.setProviderId(providerId)
                if (signInRejected) retryAfterSignIn()
                val startedAt = System.currentTimeMillis()
                // Keyed hash of the visit UUID, so Jatayu never sees the visit UUID itself.
                val sessionName = SessionNames.newName(visitUuid)
                val params = SessionParams(
                    ownerEmail = tokenProvider.email,
                    language = language,
                    fields = SUMMARY_FIELDS,
                    name = sessionName,
                )
                JatayuLog.d(
                    "Start session input",
                    JSONObject()
                        .put("ownerEmail", params.ownerEmail)
                        .put("language", params.language)
                        .put("source", params.source)
                        .put("summaryMode", params.summaryMode)
                        .put("specialty", params.specialty)
                        .put("fields", JSONArray(params.fields))
                        .put("name", params.name)
                        .put("visitUuid", visitUuid)
                        .put("patientUuid", patientUuid)
                        .toString()
                )
                AdminPanelUploader.logAuthState("recording start ${params.name}")
                // Saved before starting, so a result can always be matched back to the visit.
                SessionNames.remember(appContext, sessionName, visitUuid)
                runCatching {
                    val sessionId = VoiceDoc.startSession(params)
                    activeVisitUuid = visitUuid
                    activeSessionName = params.name
                    pausedInBackground = false
                    AdminPanelUploader.onRecordingStarted(
                        params.name.orEmpty(), patientUuid, providerId, params.ownerEmail, language, startedAt
                    )
                    JatayuLog.d("Start session response", "sessionId=$sessionId")
                    // A recording can only start after login, so any queued upload can go now.
                    AdminPanelUploader.flush()
                    JatayuLog.d { "VoiceDoc: recording visit $visitUuid, session $sessionId" }
                }.onFailure {
                    SessionNames.forget(appContext, sessionName)
                    JatayuLog.d("Start session failed", it.toString())
                    JatayuLog.e(it) { "VoiceDoc: could not start recording for visit $visitUuid" }
                }
            }
        }
    }

    /** Stops the recording for [visitUuid] and asks VoiceDoc for its transcript and summary. */
    @JvmStatic
    fun stopForVisit(visitUuid: String) {
        // Marked right away (not in the coroutine) so a Send tapped straight after already sees it.
        if (activeVisitUuid == visitUuid) markPending(visitUuid)
        scope.launch {
            lock.withLock {
                if (activeVisitUuid != visitUuid) return@withLock
                activeVisitUuid = null
                AdminPanelUploader.onRecordingEnded(activeSessionName)
                activeSessionName = null
                pausedInBackground = false
                markPending(visitUuid)
                runCatching { VoiceDoc.stop() }
                    .onSuccess(::onResult)
                    // Offline/incomplete uploads are kept by the SDK and finished later;
                    // that result arrives as a SessionCompleted event instead.
                    .onFailure { JatayuLog.w(it) { "VoiceDoc: stop for visit $visitUuid deferred/failed" } }
            }
        }
    }

    /** True while the recording is paused by [pauseForVisit] (so [resumeForVisit] only undoes our own pause). */
    @Volatile
    private var pausedInBackground = false

    /**
     * Pauses the recording of [visitUuid] while its screen is not visible (call from onStop).
     * Does nothing if that visit isn't recording.
     */
    @JvmStatic
    fun pauseForVisit(visitUuid: String) {
        if (!VoiceDoc.isInitialized) return
        scope.launch {
            lock.withLock {
                if (activeVisitUuid != visitUuid) return@withLock
                if (VoiceDoc.state.value.status != RecordingStatus.RECORDING) return@withLock
                runCatching { VoiceDoc.pause() }
                    .onSuccess {
                        pausedInBackground = true
                        JatayuLog.d("Recording paused", "visit $visitUuid, session $activeSessionName (screen in background)")
                    }
                    .onFailure { JatayuLog.w(it) { "VoiceDoc: pause for visit $visitUuid failed" } }
            }
        }
    }

    /**
     * Resumes the recording of [visitUuid] when its screen is visible again (call from onStart).
     * Only resumes a pause made by [pauseForVisit].
     */
    @JvmStatic
    fun resumeForVisit(visitUuid: String) {
        if (!VoiceDoc.isInitialized) return
        scope.launch {
            lock.withLock {
                if (activeVisitUuid != visitUuid || !pausedInBackground) return@withLock
                pausedInBackground = false
                if (VoiceDoc.state.value.status != RecordingStatus.PAUSED) return@withLock
                runCatching { VoiceDoc.resume() }
                    .onSuccess { JatayuLog.d("Recording resumed", "visit $visitUuid, session $activeSessionName (screen in foreground)") }
                    .onFailure { JatayuLog.w(it) { "VoiceDoc: resume for visit $visitUuid failed" } }
            }
        }
    }

    /** Discards the recording for [visitUuid], e.g. when the visit itself is discarded. */
    @JvmStatic
    fun cancelForVisit(visitUuid: String) {
        scope.launch {
            lock.withLock {
                if (activeVisitUuid != visitUuid) return@withLock
                activeVisitUuid = null
                AdminPanelUploader.onRecordingCancelled(activeSessionName)
                SessionNames.forget(appContext, activeSessionName)
                activeSessionName = null
                pausedInBackground = false
                clearPending(visitUuid)
                runCatching { VoiceDoc.cancel() }
                    .onFailure { JatayuLog.e(it) { "VoiceDoc: cancel for visit $visitUuid failed" } }
            }
        }
    }

    /**
     * True while the recording of [visitUuid] was stopped but its result isn't saved yet, so the
     * visit upload should wait for [ACTION_RESULT_SAVED]. Gives up after [PENDING_MAX_AGE_MS].
     */
    @JvmStatic
    fun isResultPending(visitUuid: String?): Boolean {
        if (visitUuid.isNullOrBlank() || !VoiceDoc.isInitialized) return false
        val stoppedAt = pendingPrefs().getLong(visitUuid, 0L)
        if (stoppedAt == 0L) return false
        if (System.currentTimeMillis() - stoppedAt > PENDING_MAX_AGE_MS) {
            clearPending(visitUuid)
            return false
        }
        return true
    }

    /**
     * Called by the app once the result of [visitUuid] is in its DB (or can't be saved, e.g. the
     * visit is gone). Ends the pending state and announces [ACTION_RESULT_SAVED].
     */
    @JvmStatic
    fun onResultSaved(visitUuid: String?) {
        if (visitUuid.isNullOrBlank() || !VoiceDoc.isInitialized) return
        clearPending(visitUuid)
        broadcast(Intent(ACTION_RESULT_SAVED).putExtra(EXTRA_VISIT_UUID, visitUuid))
    }

    private fun pendingPrefs() = appContext.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE)

    private fun markPending(visitUuid: String) {
        pendingPrefs().edit().putLong(visitUuid, System.currentTimeMillis()).apply()
    }

    private fun clearPending(visitUuid: String) {
        pendingPrefs().edit().remove(visitUuid).apply()
    }

    /** Signs in again and, only if that succeeds, lets the SDK retry the chunks stuck on 401. */
    private suspend fun retryAfterSignIn() {
        if (tokenProvider.refreshAccessToken() == null) return
        signInRejected = false
        VoiceDoc.retryNow()
    }

    /**
     * Recordings cut short by an app kill or crash survive in the SDK but can't be stopped
     * through [stopForVisit] any more. Finish them so their summary still reaches the visit.
     */
    private suspend fun finishInterruptedSessions() {
        val interrupted = runCatching { VoiceDoc.interruptedSessions() }
            .onFailure { JatayuLog.e(it) { "VoiceDoc: could not list interrupted sessions" } }
            .getOrDefault(emptyList())
        for (session in interrupted) {
            JatayuLog.d { "VoiceDoc: finishing interrupted session ${session.sessionId}" }
            runCatching { VoiceDoc.finishInterruptedSession(session.sessionId) }
                .onSuccess(::onResult)
                .onFailure { JatayuLog.w(it) { "VoiceDoc: interrupted session ${session.sessionId} not finished yet" } }
        }
    }

    /** Announces the VoiceDoc result, then fetches the patient summary for the same recording. */
    private fun onResult(result: FinalizeResult) {
        val sessionName = result.name
        // The name is a keyed hash, not the visit UUID: look the visit up on this phone.
        val candidates = pendingPrefs().all.keys + listOfNotNull(activeVisitUuid)
        val visitUuid = SessionNames.resolve(appContext, sessionName, candidates)
        if (visitUuid == null) {
            // Not saved to any visit, but the result still goes to the admin panel / Firebase.
            JatayuLog.e { "VoiceDoc: no visit found for session $sessionName (${result.sessionId})" }
            JatayuLog.d("Result for unknown visit, session $sessionName", rawResponseJson(result).toString())
            AdminPanelUploader.enqueue(
                sessionName = sessionName,
                visitUuid = "",
                transcript = result.transcript,
                sectionSummaryJson = result.summaryJson?.takeIf { it.isNotBlank() } ?: toJson(result.summary).toString(),
                visitSummary = result.shortSummary,
                rawResponse = rawResponseJson(result),
                fallbackAccount = tokenProvider.email,
            )
            return
        }
        SessionNames.forget(appContext, sessionName)
        // The SDK now hands the summary over as JSON text as well; fall back to the map.
        val sectionSummaryJson = result.summaryJson?.takeIf { it.isNotBlank() } ?: toJson(result.summary).toString()
        val shortSummary = result.shortSummary
        // The patient visit summary travels inside the section summary as "shortSummary",
        // so the whole result is saved together in the obs value.
        val summaryJson = withShortSummary(sectionSummaryJson, shortSummary)

        JatayuLog.d {
            "VoiceDoc: result for visit $visitUuid (session ${result.sessionId}), " +
                "transcript ${result.transcript.length} chars, summary $summaryJson, shortSummary $shortSummary"
        }
        val rawResponse = rawResponseJson(result)
        JatayuLog.d("Result (final summary) for session $sessionName", rawResponse.toString())
        broadcast(
            Intent(ACTION_RESULT_CAPTURED)
                .putExtra(EXTRA_VISIT_UUID, visitUuid)
                .putExtra(EXTRA_SESSION_NAME, sessionName)
                .putExtra(EXTRA_SESSION_ID, result.sessionId)
                .putExtra(EXTRA_TRANSCRIPT, result.transcript)
                .putExtra(EXTRA_SUMMARY_JSON, summaryJson)
                .putExtra(EXTRA_ORIGINAL_LANG_SUMMARY_JSON, toJson(result.originalLangSummary).toString())
        )
        AdminPanelUploader.enqueue(
            sessionName = sessionName,
            visitUuid = visitUuid,
            transcript = result.transcript,
            sectionSummaryJson = sectionSummaryJson,
            visitSummary = shortSummary,
            rawResponse = rawResponse,
            fallbackAccount = tokenProvider.email,
        )

        if (shortSummary.isNullOrBlank()) {
            JatayuLog.w { "VoiceDoc: result for visit $visitUuid has no patient visit summary (shortSummary)" }
        }
        // Earlier flow: patient summary fetched separately from /api/patient-visit-summary.
       /* scope.launch {
            val patientSummary = fetchPatientSummaryWithRetry(visitUuid, sessionName) ?: return@launch
            JatayuLog.d { "VoiceDoc: patient summary for visit $visitUuid: $patientSummary" }
            broadcast(
                Intent(ACTION_PATIENT_SUMMARY_CAPTURED)
                    .putExtra(EXTRA_VISIT_UUID, visitUuid)
                    .putExtra(EXTRA_SESSION_NAME, sessionName)
                    .putExtra(EXTRA_PATIENT_SUMMARY_JSON, patientSummary)
            )
        }*/
    }

    // ---- Admin panel upload: see AdminPanelUploader ----

    /**
     * Tells the recorder where the admin panel API is and how to authenticate. Suppliers, because
     * the server URL and JWT can change after login; they are read on every send.
     *
     * @param baseUrl e.g. "https://nasstaging.intelehealth.org:3004"
     * @param jwt auth-gateway JWT (without "Bearer ")
     */
    @JvmStatic
    fun setAdminPanel(baseUrl: Supplier<String?>, jwt: Supplier<String?>) {
        if (VoiceDoc.isInitialized) AdminPanelUploader.configure(baseUrl, jwt)
    }

    /**
     * Firebase Realtime DB fallback: if the admin panel API call fails, the upload is saved at
     * `<rootPath>/voicedoc_transcripts/<visitUuid>/<sessionName>` instead. Call before
     * [setAdminPanel] so uploads queued from an earlier run can use it too.
     *
     * @param dbUrl Realtime DB URL, e.g. "https://<project>-default-rtdb.<region>.firebasedatabase.app/"
     * @param rootPath e.g. "nasstaging_intelehealth_org"; null or blank turns the fallback off
     */
    @JvmStatic
    fun setFirebaseBackup(dbUrl: String?, rootPath: String?) {
        AdminPanelUploader.configureFirebase(dbUrl, rootPath)
    }

    /** Sends uploads queued while logged out. Optional: call right after a successful login. */
    @JvmStatic
    fun onLoggedIn() {
        if (VoiceDoc.isInitialized) AdminPanelUploader.flush()
    }

    /** The full Jatayu result as JSON, for the debug log and the upload's rawResponse. */
    private fun rawResponseJson(result: FinalizeResult): JSONObject = JSONObject()
        .put("sessionId", result.sessionId)
        .put("name", result.name)
        .put("transcript", result.transcript)
        .put("summary", parseJson(result.summaryJson) ?: toJson(result.summary))
        .put("shortSummary", result.shortSummary)
        .put("originalLangSummary", toJson(result.originalLangSummary))
        .put("medicineChoices", JSONArray(result.medicineChoices.map { it.toString() }))
        .put("summaryKey", result.summaryKey)
        .put("transcriptKey", result.transcriptKey)

    private fun parseJson(json: String?): Any? =
        json?.takeIf { it.isNotBlank() }?.let { runCatching { JSONTokener(it).nextValue() }.getOrNull() }

    /**
     * Adds [shortSummary] to the section summary object under [KEY_SHORT_SUMMARY]. If the summary
     * isn't a JSON object, wraps it as {"summary": <it>, "patientSummary": ...} so nothing is lost.
     */
    private fun withShortSummary(summaryJson: String, shortSummary: String?): String {
        if (shortSummary.isNullOrBlank()) return summaryJson
        val obj = runCatching { JSONObject(summaryJson) }.getOrNull()
            ?: JSONObject().put("summary", runCatching { JSONTokener(summaryJson).nextValue() }.getOrNull() ?: summaryJson)
        return obj.put(KEY_SHORT_SUMMARY, shortSummary).toString()
    }

    /**
     * Calls /api/patient-visit-summary until it returns a summary, waiting longer each time.
     * Only attempts made with internet count towards the limit; while offline it waits for the
     * connection to come back (as long as the app process is alive).
     */
    private suspend fun fetchPatientSummaryWithRetry(visitUuid: String?, sessionName: String): String? {
        val attempts = PATIENT_SUMMARY_RETRY_DELAYS_MS.size + 1
        var attempt = 0
        while (true) {
            if (!networkWaiter.isOnline()) {
                JatayuLog.w { "VoiceDoc: offline, patient summary for visit $visitUuid waits for internet" }
                networkWaiter.awaitOnline()
            }
            JatayuLog.d { "VoiceDoc: fetching patient summary for visit $visitUuid (attempt ${attempt + 1}/$attempts)" }
            val result = runCatching { patientSummaryApi.fetch(sessionName) }
            result.getOrNull()?.let { return it }
            // Connection dropped during the call: not the server's answer, so don't count it.
            if (!networkWaiter.isOnline()) continue

            attempt++
            if (attempt == attempts) {
                JatayuLog.e(result.exceptionOrNull()) { "VoiceDoc: patient summary for visit $visitUuid failed after $attempts attempts" }
                return null
            }
            val wait = PATIENT_SUMMARY_RETRY_DELAYS_MS[attempt - 1]
            JatayuLog.w { "VoiceDoc: patient summary for visit $visitUuid not available (attempt $attempt/$attempts): ${result.exceptionOrNull()?.message}; retrying in ${wait / 1000}s" }
            delay(wait)
        }
    }

    private fun broadcast(intent: Intent) {
        LocalBroadcastManager.getInstance(appContext).sendBroadcast(intent)
    }

    /** The SDK returns each summary section as JSON text; nest it as real JSON. */
    private fun toJson(sections: Map<String, Any?>?): JSONObject = JSONObject().apply {
        sections?.forEach { (section, value) ->
            put(section, when (value) {
                is String -> runCatching { JSONTokener(value).nextValue() }.getOrDefault(value)
                else -> JSONObject.wrap(value) ?: JSONObject.NULL
            })
        }
    }
}
