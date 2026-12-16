package org.intelehealth.app.activities.prescription.thermalprinter

import java.util.Locale

/** View/Print "Vitals" and "Diagnostics" blocks; a value not taken prints as NA. */
object PrintSlipSections {

    const val NOT_AVAILABLE = "NA"

    // Temperature is passed as it should be shown (already in °F when fahrenheit is true)
    fun vitals(
        height: String?, weight: String?, bpSys: String?, bpDia: String?, pulse: String?,
        temperature: String?, fahrenheit: Boolean, spo2: String?, resp: String?,
    ): String = section(
        "vitals", "Vitals", listOf(
            "Height (cm)" to height,
            "Weight (kg)" to weight,
            "BMI" to bmi(height, weight),
            "BP" to bp(bpSys, bpDia),
            "Pulse (bpm)" to pulse,
            (if (fahrenheit) "Temperature (F)" else "Temperature (C)") to temperature,
            "SpO2 (%)" to spo2,
            "Respiratory Rate" to resp,
        )
    )

    fun diagnostics(
        glucoseRandom: String?, glucoseFasting: String?, glucosePostPrandial: String?, hemoglobin: String?,
        uricAcid: String?, cholesterol: String?, hba1c: String?,
    ): String = section(
        "diagnostics", "Diagnostics", listOf(
            "Glucose (Random)" to glucoseRandom,
            "Glucose (Fasting)" to glucoseFasting,
            "Glucose (Post-Prandial)" to glucosePostPrandial,
            "HGB" to hemoglobin,
            "Uric Acid" to uricAcid,
            "Total Cholesterol" to cholesterol,
            "Diabetes HBA1C" to hba1c,
        )
    )

    // Same formula and rounding as the Vitals Summary: kg / m², 2 decimals; null without both
    fun bmi(height: String?, weight: String?): String? {
        val h = height?.trim()?.toDoubleOrNull() ?: return null
        val w = weight?.trim()?.toDoubleOrNull() ?: return null
        if (h <= 0) return null
        return String.format(Locale.ENGLISH, "%.2f", w * 10000 / (h * h))
    }

    // "120/80"; null when no BP was taken
    fun bp(sys: String?, dia: String?): String? {
        if (sys.isNullOrBlank() && dia.isNullOrBlank()) return null
        return "${valueOrNa(sys)}/${valueOrNa(dia)}"
    }

    fun valueOrNa(value: String?): String =
        value?.trim()?.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) } ?: NOT_AVAILABLE

    private fun section(id: String, heading: String, rows: List<Pair<String, String?>>): String {
        val lines = rows.joinToString(" <br> ") { (label, value) -> "-$label: ${valueOrNa(value)}" }
        return "<b id=\"${id}_heading\">* $heading</b><br><id=\"$id\" " +
                "style=\"font-size:12pt;margin:0px; padding: 0px;\">$lines <br><br>"
    }
}
