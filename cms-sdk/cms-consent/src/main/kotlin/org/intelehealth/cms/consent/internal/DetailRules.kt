package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.SubstituteConsentPolicy
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MAX_TEXT = 200

/** Checks one detail value; returns the problem, or null when it is fine. */
internal object DetailRules {
    private val MOBILE = Regex("^(\\+91)?[6-9][0-9]{9}$")
    private val ID_DIGITS = Regex("^[A-Za-z0-9]+$")
    private val DATE = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    /** The only values [detail] may take; empty when it is free text. */
    fun options(
        detail: ConsentDetail,
        policy: SubstituteConsentPolicy,
    ): List<String> =
        when (detail) {
            // DPDP Rule 11: only these bodies can appoint a lawful guardian of an adult.
            ConsentDetail.ORDER_ISSUING_BODY -> policy.lawfulGuardianAuthorities.map { it.value }
            else -> emptyList()
        }

    fun problem(
        detail: ConsentDetail,
        value: String,
        policy: SubstituteConsentPolicy,
    ): String? {
        val idDigitsStored = policy.idProofDigitsStored
        val options = options(detail, policy)
        return when {
            options.isNotEmpty() -> "must be one of ${options.joinToString()}".takeUnless { value in options }
            else -> textProblem(detail, value, idDigitsStored)
        }
    }

    private fun textProblem(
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

    /** Exactly yyyy-MM-dd and a real date: no trailing text, no 2026-02-30. */
    fun isDate(value: String): Boolean {
        if (!DATE.matches(value)) return false
        val position = ParsePosition(0)
        val parsed = format().parse(value, position)
        return parsed != null && position.index == value.length
    }

    /** [millis] as yyyy-MM-dd in the phone's time zone; such dates compare correctly as text. */
    fun isoDate(millis: Long): String = format().format(Date(millis))

    private fun format() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
}
