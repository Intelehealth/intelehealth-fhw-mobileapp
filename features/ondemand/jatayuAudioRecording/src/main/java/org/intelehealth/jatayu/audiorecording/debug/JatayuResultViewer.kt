package org.intelehealth.jatayu.audiorecording.debug

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.intelehealth.jatayu.audiorecording.VisitVoiceRecorder
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * TEMP Jatayu debug viewer - not an app feature, remove once the Jatayu results are verified.
 *
 * Full-screen popup showing what was saved for a visit's HW-patient conversation:
 * the obs value (sessionName, summary incl. shortSummary, transcript); older results kept the
 * patient summary in the obs comments, which is used as a fallback.
 * The caller reads the obs and passes the raw strings; this class never touches the DB.
 * Everything is built in code so the module needs no resources.
 */
object JatayuResultViewer {

    private const val PRIMARY = 0xFF2E1E91.toInt()
    private const val TEXT = 0xFF212121.toInt()
    private const val MUTED = 0xFF757575.toInt()
    private const val SCREEN_BG = 0xFFF3F2F8.toInt()
    private const val CARD_BG = Color.WHITE
    private const val DIVIDER = 0xFFE4E2EE.toInt()
    private const val CHIP_BG = 0xFFE8E6F5.toInt()

    /** Where the patient summary sits inside the summary: the current key, then the old one. */
    private val summaryKeys = listOf(VisitVoiceRecorder.KEY_SHORT_SUMMARY, "shortSummary").distinct()

    @JvmStatic
    fun show(context: Context, visitUuid: String?, obsValueJson: String?, obsCommentsJson: String?) {
        val dialog = Dialog(context, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 24))
        }
        fill(context, content, visitUuid, obsValueJson, obsCommentsJson)

        val bar = topBar(context) { dialog.dismiss() }
        val barPadTop = bar.paddingTop
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(SCREEN_BG)
            addView(bar)
            addView(ScrollView(context).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                addView(content)
            })
        }
        // Edge-to-edge (targetSdk 35+): keep the top bar below the status bar and the list
        // above the navigation bar. The purple bar extends behind the status bar.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            bar.setPadding(bar.paddingLeft, barPadTop + sys.top, bar.paddingRight, bar.paddingBottom)
            v.setPadding(sys.left, 0, sys.right, sys.bottom)
            insets
        }
        dialog.setContentView(root)
        dialog.window?.let { w ->
            WindowCompat.setDecorFitsSystemWindows(w, false)
            WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightStatusBars = false
        }
        dialog.show()
    }

    // ---- content ----

    private fun fill(ctx: Context, parent: LinearLayout, visitUuid: String?, valueJson: String?, commentsJson: String?) {
        if (valueJson.isNullOrBlank()) {
            parent.addView(card(ctx, "No result yet").also {
                it.addView(body(ctx, "No Jatayu result saved for this visit yet."))
            })
            parent.addView(footer(ctx, "Visit: ${visitUuid.orEmpty()}"))
            return
        }
        val value = runCatching { JSONObject(valueJson) }.getOrNull()
        if (value == null) {
            parent.addView(card(ctx, "Saved value").also { it.addView(body(ctx, valueJson)) })
            return
        }

        // 1. Patient summary - summary.<KEY_SHORT_SUMMARY>; older results used "shortSummary"
        // inside the summary, or the obs comments.
        val summary = value.opt("summary")
        val patientSummary = summaryKeys.asSequence()
            .mapNotNull { (summary as? JSONObject)?.optString(it)?.takeIf { s -> s.isNotBlank() } }
            .firstOrNull() ?: commentsJson
        parent.addView(card(ctx, "Patient summary").also { c ->
            val parsed = patientSummary?.takeIf { it.isNotBlank() }
                ?.let { runCatching { JSONTokener(it).nextValue() }.getOrNull() }
            when {
                patientSummary.isNullOrBlank() -> c.addView(body(ctx, "Not received.", MUTED))
                parsed is JSONObject || parsed is JSONArray -> renderAny(ctx, c, parsed)
                else -> c.addView(body(ctx, patientSummary))
            }
        })

        // 2. Clinical summary - one card per non-empty section, empty ones listed at the end.
        val empty = mutableListOf<String>()
        if (summary is JSONObject) {
            summary.keys().forEach { key ->
                if (key in summaryKeys) return@forEach
                val section = summary.opt(key)
                if (isEmpty(section)) {
                    empty += humanize(key)
                } else {
                    val count = (section as? JSONArray)?.length()
                    parent.addView(card(ctx, humanize(key), count).also { renderAny(ctx, it, section) })
                }
            }
        } else if (!isEmpty(summary)) {
            parent.addView(card(ctx, "Summary").also { renderAny(ctx, it, summary) })
        }

        // 3. Transcript.
        parent.addView(card(ctx, "Transcript").also {
            it.addView(body(ctx, value.optString("transcript").ifBlank { "-" }))
        })

        if (empty.isNotEmpty()) {
            parent.addView(card(ctx, "Empty sections").also {
                it.addView(body(ctx, empty.joinToString(" · "), MUTED))
            })
        }
        parent.addView(footer(ctx, "Visit: ${visitUuid.orEmpty()}\nSession: ${value.optString("sessionName")}"))
    }

    /** Lists become items separated by dividers; objects become "Label: value" lines. */
    private fun renderAny(ctx: Context, parent: LinearLayout, any: Any?) {
        when (any) {
            is JSONArray -> {
                var first = true
                for (i in 0 until any.length()) {
                    val item = any.opt(i)
                    if (isEmpty(item)) continue
                    if (!first) parent.addView(divider(ctx))
                    first = false
                    if (item is JSONObject) renderObject(ctx, parent, item)
                    else parent.addView(body(ctx, "• ${scalar(item)}"))
                }
            }
            is JSONObject -> renderObject(ctx, parent, any)
            else -> parent.addView(body(ctx, scalar(any)))
        }
    }

    private fun renderObject(ctx: Context, parent: LinearLayout, obj: JSONObject) {
        val sb = SpannableStringBuilder()
        obj.keys().forEach { key ->
            val v = obj.opt(key)
            if (isEmpty(v)) return@forEach
            val text = when (v) {
                is JSONArray -> (0 until v.length()).map { v.opt(it) }.filterNot { isEmpty(it) }
                    .joinToString(", ") { if (it is JSONObject) inline(it) else scalar(it) }
                is JSONObject -> inline(v)
                else -> scalar(v)
            }
            if (sb.isNotEmpty()) sb.append('\n')
            val start = sb.length
            sb.append(humanize(key)).append(": ")
            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(MUTED), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(text)
        }
        if (sb.isNotEmpty()) parent.addView(body(ctx, sb))
    }

    private fun inline(obj: JSONObject): String =
        obj.keys().asSequence().filterNot { isEmpty(obj.opt(it)) }
            .joinToString(", ") { "${humanize(it)}: ${scalar(obj.opt(it))}" }

    private fun scalar(v: Any?): String = when (v) {
        null, JSONObject.NULL -> "-"
        is JSONObject, is JSONArray -> v.toString()
        else -> v.toString()
    }

    private fun isEmpty(v: Any?): Boolean = when (v) {
        null, JSONObject.NULL -> true
        is String -> v.isBlank()
        is JSONArray -> (0 until v.length()).all { isEmpty(v.opt(it)) }
        is JSONObject -> v.keys().asSequence().all { isEmpty(v.opt(it)) }
        else -> false
    }

    /** "complaintName" / "dia_bp" / "ICD-10 Codes" -> "Complaint name" / "Dia bp" / "ICD-10 Codes". */
    private fun humanize(key: String): String {
        if (key.contains(' ')) return key
        val words = key.replace('_', ' ')
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .lowercase()
        return words.replaceFirstChar { it.uppercase() }
    }

    // ---- views ----

    private fun topBar(ctx: Context, onClose: () -> Unit): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(PRIMARY)
        setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 8), dp(ctx, 14))
        addView(TextView(ctx).apply {
            text = "Jatayu result"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        addView(TextView(ctx).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setPadding(dp(ctx, 12), dp(ctx, 4), dp(ctx, 12), dp(ctx, 4))
            contentDescription = "Close"
            setOnClickListener { onClose() }
        })
    }

    private fun card(ctx: Context, title: String, count: Int? = null): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(CARD_BG)
            cornerRadius = dp(ctx, 12).toFloat()
            setStroke(dp(ctx, 1), DIVIDER)
        }
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = dp(ctx, 10) }

        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(ctx, 6))
            addView(TextView(ctx).apply {
                text = title
                setTextColor(PRIMARY)
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            })
            if (count != null && count > 1) addView(TextView(ctx).apply {
                text = count.toString()
                setTextColor(PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                background = GradientDrawable().apply { setColor(CHIP_BG); cornerRadius = dp(ctx, 10).toFloat() }
                setPadding(dp(ctx, 8), dp(ctx, 1), dp(ctx, 8), dp(ctx, 1))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginStart = dp(ctx, 8) }
            })
        })
    }

    private fun body(ctx: Context, text: CharSequence, color: Int = TEXT): TextView = TextView(ctx).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setLineSpacing(dp(ctx, 3).toFloat(), 1f)
        setTextIsSelectable(true)
        setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
    }

    private fun divider(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(DIVIDER)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1))
            .apply { topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 6) }
    }

    private fun footer(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        setTextColor(MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextIsSelectable(true)
        setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), 0)
    }

    private fun dp(context: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
