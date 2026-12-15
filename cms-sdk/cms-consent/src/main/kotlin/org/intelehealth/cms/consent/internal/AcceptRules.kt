package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PurposeId
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.JurisdictionPack

/** What a session holds when [DefaultConsentSession.accept] is called. */
internal class Answers(
    val route: ConsentRoute,
    val policy: ActivePolicy,
    val language: String?,
    val noticeRead: Boolean,
    val details: Map<ConsentDetail, String>,
    val choices: Map<PurposeId, Choice>,
    val evidenceId: String?,
    val orderPhotoId: String?,
)

/** Every rule [DefaultConsentSession.accept] checks, in the order the health worker meets them. */
internal object AcceptRules {
    fun check(
        answers: Answers,
        pack: JurisdictionPack,
        today: String,
    ): CmsResult.Failure? =
        when {
            !answers.route.canConsent -> refused("route ${answers.route.id} cannot give consent")
            answers.language == null -> invalid("language", "select the notice language")
            pack.consentCapture.noticeBeforeCapture && !answers.noticeRead -> refused("the notice was not read")
            else ->
                missingDetail(answers)
                    ?: orderDates(answers, today)
                    ?: missingEvidence(answers, pack)
                    ?: missingPurpose(answers)
        }

    private fun missingDetail(answers: Answers): CmsResult.Failure? {
        val missing =
            answers.route.requiredDetails
                .filterNot { it == ConsentDetail.ORDER_PHOTO }
                .firstOrNull { answers.details[it].isNullOrBlank() }
        return when {
            missing != null -> invalid(missing.value, "required on route ${answers.route.id}")
            ConsentDetail.ORDER_PHOTO in answers.route.requiredDetails && answers.orderPhotoId == null ->
                invalid(ConsentDetail.ORDER_PHOTO.value, "attach the guardianship order photo")
            else -> null
        }
    }

    /** Dates are yyyy-MM-dd ([DetailRules.isDate]), so they compare correctly as text. */
    private fun orderDates(
        answers: Answers,
        today: String,
    ): CmsResult.Failure? {
        val issued = answers.details[ConsentDetail.ORDER_DATE]
        val expiry = answers.details[ConsentDetail.ORDER_EXPIRY]
        return when {
            issued != null && issued > today -> invalid(ConsentDetail.ORDER_DATE.value, "is in the future")
            expiry != null && expiry < today -> invalid(ConsentDetail.ORDER_EXPIRY.value, "the order has expired")
            issued != null && expiry != null && expiry < issued ->
                invalid(ConsentDetail.ORDER_EXPIRY.value, "is before the order date")
            else -> null
        }
    }

    private fun missingEvidence(
        answers: Answers,
        pack: JurisdictionPack,
    ): CmsResult.Failure? =
        if (pack.evidence.required && answers.evidenceId == null) {
            invalid("evidence", "record the consent clip or a witnessed gesture")
        } else {
            null
        }

    private fun missingPurpose(answers: Answers): CmsResult.Failure? {
        val off = answers.policy.purposes.filter { it.required && answers.choices[it.id]?.granted != true }
        if (off.isEmpty()) return null
        return refused("required purposes not granted: ${off.joinToString { it.id.value }}")
    }
}
