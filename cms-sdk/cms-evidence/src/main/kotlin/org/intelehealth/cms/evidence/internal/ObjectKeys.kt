package org.intelehealth.cms.evidence.internal

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Builds the S3 object key from config, e.g. "{kind}-{date}-{patientUuid}-{evidenceId}"
 * → consent-audio-2026-12-11-<patient UUID>-<evidence id>. The evidence id keeps two
 * consents on the same day from overwriting each other (open question B13).
 */
internal object ObjectKeys {
    private val SAFE = Regex("^[A-Za-z0-9-]{1,64}$")

    fun build(
        format: String,
        kind: String,
        createdAtMillis: Long,
        patientUuid: String,
        evidenceId: String,
    ): String {
        require(SAFE.matches(patientUuid)) { "patientUuid may contain only letters, digits and '-'" }
        val date =
            SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date(createdAtMillis))
        return format
            .replace("{kind}", kind)
            .replace("{date}", date)
            .replace("{patientUuid}", patientUuid)
            .replace("{evidenceId}", evidenceId)
    }
}
