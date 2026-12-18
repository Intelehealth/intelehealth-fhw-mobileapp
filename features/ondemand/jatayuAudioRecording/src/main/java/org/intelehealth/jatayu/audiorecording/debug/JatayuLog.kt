package org.intelehealth.jatayu.audiorecording.debug

import android.util.Log
import org.intelehealth.jatayu.audiorecording.BuildConfig

/**
 * The only logger of the Jatayu module, under logcat tag [TAG]
 * (filter with `adb logcat -s JatayuDebug`). Debug builds only: in a release build nothing is
 * written and the message lambdas aren't even run.
 *
 * Logcat cuts a single line at ~4 KB, so long text (transcripts, summary JSON) is written in
 * numbered parts.
 */
internal object JatayuLog {

    const val TAG = "JatayuDebug"
    private const val CHUNK = 3500

    /** A labelled block of text, e.g. a request or response body. */
    fun d(label: String, text: String?) {
        if (!BuildConfig.DEBUG) return
        write(Log.DEBUG, label, text ?: "null", null)
    }

    fun d(message: () -> String) = log(Log.DEBUG, null, message)

    fun i(message: () -> String) = log(Log.INFO, null, message)

    fun w(error: Throwable? = null, message: () -> String) = log(Log.WARN, error, message)

    fun e(error: Throwable? = null, message: () -> String) = log(Log.ERROR, error, message)

    private fun log(priority: Int, error: Throwable?, message: () -> String) {
        if (!BuildConfig.DEBUG) return
        write(priority, null, message(), error)
    }

    private fun write(priority: Int, label: String?, body: String, error: Throwable?) {
        val prefix = if (label == null) "" else "$label: "
        if (body.length <= CHUNK) {
            Log.println(priority, TAG, prefix + body)
        } else {
            val parts = (body.length + CHUNK - 1) / CHUNK
            val head = label ?: "(long message)"
            for (i in 0 until parts) {
                val part = body.substring(i * CHUNK, minOf(body.length, (i + 1) * CHUNK))
                Log.println(priority, TAG, "$head [${i + 1}/$parts]: $part")
            }
        }
        if (error != null) Log.println(priority, TAG, Log.getStackTraceString(error))
    }
}
