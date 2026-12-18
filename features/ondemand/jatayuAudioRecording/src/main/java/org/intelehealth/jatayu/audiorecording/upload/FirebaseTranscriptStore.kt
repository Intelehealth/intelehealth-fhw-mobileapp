package org.intelehealth.jatayu.audiorecording.upload

import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.intelehealth.jatayu.audiorecording.debug.JatayuLog
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Fallback for [AdminPanelUploader]: when the admin panel API call fails, the same upload body is
 * saved to Firebase Realtime DB at `<rootPath>/voicedoc_transcripts/<visitUuid>/<sessionName>`.
 *
 * `summary` and `rawResponse` are stored as JSON text: Firebase rejects keys containing
 * `. / # $ [ ]`, and Jatayu section names are free text.
 */
internal object FirebaseTranscriptStore {

    private const val NODE = "voicedoc_transcripts"
    /** Without a connection Firebase keeps the write pending; stop waiting after this. */
    private const val WRITE_TIMEOUT_MS = 30_000L
    private const val OK = "ok"
    /** Fields stored as JSON text instead of nested objects. */
    private val AS_TEXT = setOf("summary", "rawResponse")

    @Volatile
    private var dbUrl: String? = null
    @Volatile
    private var rootPath: String? = null

    val isConfigured get() = !dbUrl.isNullOrBlank() && !rootPath.isNullOrBlank()

    fun configure(dbUrl: String?, rootPath: String?) {
        this.dbUrl = dbUrl
        this.rootPath = rootPath?.trim('/')
    }

    /** Saves [body]; returns true once Firebase confirms the write. */
    suspend fun save(sessionName: String, body: JSONObject, adminPanelError: String?): Boolean {
        val url = dbUrl ?: return false
        val root = rootPath ?: return false
        val visitUuid = body.optString("visitUuid").ifBlank { "unknown" }
        val path = "$root/$NODE/$visitUuid/$sessionName"
        val value = toMap(body).apply {
            put("adminPanelStatus", "failed")
            put("adminPanelError", adminPanelError)
            put("savedAt", ServerValue.TIMESTAMP)
        }
        JatayuLog.d("Firebase request set $path", body.toString())
        // OK on success, the Firebase error message on failure, null on timeout.
        val result: String? = runCatching {
            withTimeoutOrNull(WRITE_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    FirebaseDatabase.getInstance(url).getReference(path)
                        .setValue(value) { err, _ -> if (cont.isActive) cont.resume(err?.message ?: OK) }
                }
            }
        }.getOrElse { it.toString() }
        return when (result) {
            OK -> {
                JatayuLog.d("Firebase response", "saved $path")
                true
            }
            null -> {
                JatayuLog.d("Firebase response", "timed out after ${WRITE_TIMEOUT_MS / 1000}s for $path")
                JatayuLog.w { "VoiceDoc: Firebase save timed out for $sessionName" }
                false
            }
            else -> {
                JatayuLog.d("Firebase response", "failed for $path: $result")
                JatayuLog.w { "VoiceDoc: Firebase save failed for $sessionName: $result" }
                false
            }
        }
    }

    private fun toMap(json: JSONObject): MutableMap<String, Any?> {
        val map = HashMap<String, Any?>()
        json.keys().forEach { key ->
            val v = json.opt(key)
            map[key] = when {
                v == null || v == JSONObject.NULL -> null
                key in AS_TEXT -> v.toString()
                v is JSONObject || v is org.json.JSONArray -> v.toString()
                else -> v
            }
        }
        return map
    }
}
