package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.india.DpdpConsentRoutes
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderDateRulesTest {
    private val today = "2026-12-11"

    /** A complete lawful-guardian consent with the given order dates. */
    private fun answers(
        issued: String,
        expiry: String,
    ): Answers {
        val details =
            DpdpConsentRoutes.LAWFUL_GUARDIAN.requiredDetails
                .filterNot { it == ConsentDetail.ORDER_PHOTO }
                .associateWith { "1234" } +
                mapOf(ConsentDetail.ORDER_DATE to issued, ConsentDetail.ORDER_EXPIRY to expiry)
        return Answers(
            route = DpdpConsentRoutes.LAWFUL_GUARDIAN,
            policy = policy(),
            language = "en",
            noticeRead = true,
            details = details,
            choices = mapOf(TREATMENT to Choice(true, 0L)),
            evidenceId = "clip-1",
            orderPhotoId = "photo-1",
        )
    }

    private fun problemField(
        issued: String,
        expiry: String,
    ): String? {
        val failure = AcceptRules.check(answers(issued, expiry), DpdpIndia, today) ?: return null
        return (failure.error as CmsError.Validation).problems.single().field
    }

    @Test
    fun aValidOrderIsAccepted() {
        assertNull(problemField(issued = "2026-01-05", expiry = "2027-01-05"))
        assertNull(problemField(issued = today, expiry = today))
    }

    @Test
    fun anExpiredOrderIsRefused() {
        assertEquals(ConsentDetail.ORDER_EXPIRY.value, problemField(issued = "2025-01-05", expiry = "2026-12-10"))
    }

    @Test
    fun anOrderDatedInTheFutureIsRefused() {
        assertEquals(ConsentDetail.ORDER_DATE.value, problemField(issued = "2026-12-12", expiry = "2027-12-12"))
    }

    @Test
    fun anExpiryBeforeTheOrderDateIsRefused() {
        assertEquals(ConsentDetail.ORDER_EXPIRY.value, problemField(issued = "2026-12-11", expiry = "2026-12-01"))
    }

    @Test
    fun datesMustBeExactlyYearMonthDay() {
        assertTrue(DetailRules.isDate("2026-12-11"))
        assertFalse(DetailRules.isDate("2026-12-11x"))
        assertFalse(DetailRules.isDate("2026-02-30"))
        assertFalse(DetailRules.isDate("2026-1-5"))
    }
}
