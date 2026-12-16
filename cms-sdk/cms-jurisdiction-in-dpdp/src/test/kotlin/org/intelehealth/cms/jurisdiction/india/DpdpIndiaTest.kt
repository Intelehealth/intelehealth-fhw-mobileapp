package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.DataPrincipalRight
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.PreScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** DPDP-specific values, checked against the architecture doc and the audio consent workflow. */
class DpdpIndiaTest {
    private val routing = DpdpIndia.consentRouting

    @Test
    fun adultWithoutSupportIsAdultRoute() {
        val route = routing.route(PreScreen(under18 = false))
        assertEquals(DpdpConsentRoutes.ADULT, route)
        assertEquals("VOICE_AFFIRMATION", route.consentMechanism)
        assertFalse(route.recordsGuardianConsent)
    }

    @Test
    fun minorIsParentRouteEvenWhenSupportIsNeeded() {
        val route = routing.route(PreScreen(under18 = true, needsSupport = true))
        assertEquals(DpdpConsentRoutes.MINOR, route)
        assertEquals("PARENT_VOICE_AFFIRMATION", route.consentMechanism)
        assertTrue(route.recordsGuardianConsent)
        assertTrue(ConsentDetail.ID_PROOF_LAST_DIGITS in route.requiredDetails)
        assertTrue(ConsentDetail.MOBILE in route.optionalDetails)
    }

    @Test
    fun adultWhoCanDecideWithSupportIsRoute1() {
        val route = routing.route(PreScreen(under18 = false, needsSupport = true, canDecideWithSupport = true))
        assertEquals(DpdpConsentRoutes.SUPPORTED_ADULT, route)
        assertEquals("SUPPORTED_VOICE_AFFIRMATION", route.consentMechanism)
        assertFalse(route.recordsGuardianConsent)
    }

    @Test
    fun adultWithLawfulGuardianIsRoute2WithOrderPhoto() {
        val route =
            routing.route(
                PreScreen(under18 = false, needsSupport = true, canDecideWithSupport = false, hasLawfulGuardian = true),
            )
        assertEquals(DpdpConsentRoutes.LAWFUL_GUARDIAN, route)
        assertEquals("GUARDIAN_VOICE_AFFIRMATION", route.consentMechanism)
        assertTrue(route.recordsGuardianConsent)
        assertTrue(ConsentDetail.ORDER_PHOTO in route.requiredDetails)
    }

    @Test
    fun adultWithoutLawfulGuardianCannotConsent() {
        val route =
            routing.route(
                PreScreen(
                    under18 = false,
                    needsSupport = true,
                    canDecideWithSupport = false,
                    hasLawfulGuardian = false,
                ),
            )
        assertEquals(DpdpConsentRoutes.NO_VALID_CONSENT, route)
        assertFalse(route.canConsent)
    }

    @Test(expected = IllegalArgumentException::class)
    fun supportAnswerIsRequiredWhenSupportIsNeeded() {
        PreScreen(under18 = false, needsSupport = true)
    }

    @Test
    fun ageMismatchIsDetected() {
        assertFalse(routing.isConsistentWithAge(DpdpConsentRoutes.ADULT, 17))
        assertTrue(routing.isConsistentWithAge(DpdpConsentRoutes.ADULT, 18))
        assertTrue(routing.isConsistentWithAge(DpdpConsentRoutes.MINOR, 17))
        assertFalse(routing.isConsistentWithAge(DpdpConsentRoutes.MINOR, 18))
    }

    @Test
    fun englishPlusTwentyTwoLanguages() {
        assertEquals(23, DpdpIndia.language.supportedLanguages.size)
        assertEquals(LanguageCode("en"), DpdpIndia.language.defaultLanguage)
    }

    @Test
    fun deviceLocalesMapToApiCodes() {
        val language = DpdpIndia.language
        assertEquals(LanguageCode("en"), language.toApiCode(Locale.forLanguageTag("en-IN")))
        assertEquals(LanguageCode("hi"), language.toApiCode(Locale.forLanguageTag("hi-IN")))
        assertEquals(LanguageCode("te"), language.toApiCode(Locale.forLanguageTag("te")))
        assertEquals(LanguageCode("kok"), language.toApiCode(Locale.forLanguageTag("gom-IN")))
        assertNull(language.toApiCode(Locale.FRENCH))
    }

    @Test
    fun evidenceMatchesWorkflow() {
        assertEquals(15, DpdpIndia.evidence.minClipSeconds)
        assertEquals("SHA-256", DpdpIndia.evidence.hashAlgorithm)
        assertTrue(DpdpIndia.evidence.allowWitnessedGesture)
    }

    @Test
    fun noPortabilityRightUnderDpdp() {
        assertFalse(DpdpIndia.rights.supports(DataPrincipalRight.PORTABILITY))
        assertTrue(DpdpIndia.rights.supports(DataPrincipalRight.ERASURE))
    }

    @Test
    fun onlyIndiaHostedEndpoints() {
        assertTrue(DpdpIndia.dataResidency.isAllowedRegion("in"))
        assertFalse(DpdpIndia.dataResidency.isAllowedRegion("US"))
    }
}
