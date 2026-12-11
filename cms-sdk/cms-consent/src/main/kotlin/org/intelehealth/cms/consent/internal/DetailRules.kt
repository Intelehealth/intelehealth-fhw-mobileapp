package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.jurisdiction.ConsentDetail
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

private const val MAX_TEXT = 200

/** Checks one detail value; returns the problem, or null when it is fine. */
internal object DetailRules {
    private val MOBILE = Regex("^(\\+91)?[6-9][0-9]{9}$")
    private val ID_DIGITS = Regex("^[A-Za-z0-9]+$")

    fun problem(
        detail: ConsentDetail,
        value: String,
        idDigitsStored: Int,
    ): String? =
        when (detail) {
            ConsentDetail.MOBILE -> "must be a 10-digit mobile number".takeUnless { MOBILE.matches(value) }
            ConsentDetail.ID_PROOF_LAST_DIGITS ->
                "only the last $idDigitsStored letters or digits of the ID may be stored".takeUnless {
                    value.length <= idDigitsStored && ID_DIGITS.matches(value)
                }
            ConsentDetail.ORDER_DATE, ConsentDetail.ORDER_EXPIRY ->
                "must be a date as yyyy-MM-dd".takeUnless { isDate(value) }
            else -> "must be 1 to $MAX_TEXT characters".takeUnless { value.length in 1..MAX_TEXT }
        }

    private fun isDate(value: String): Boolean =
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }.parse(value) != null
        } catch (_: ParseException) {
            false
        }
}
