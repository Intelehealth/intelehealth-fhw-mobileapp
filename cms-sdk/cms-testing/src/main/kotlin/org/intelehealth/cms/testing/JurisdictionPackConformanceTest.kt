package org.intelehealth.cms.testing

import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.DataPrincipalRight
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import org.intelehealth.cms.jurisdiction.PreScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Locale

/**
 * Shared checks every jurisdiction pack must pass, so a new country cannot ship with
 * a policy missing or an impossible value. Extend it in the pack's own tests:
 *
 * ```
 * class MyPackConformanceTest : JurisdictionPackConformanceTest() {
 *     override val pack = MyPack
 * }
 * ```
 */
@Suppress("TooManyFunctions")
public abstract class JurisdictionPackConformanceTest {
    public abstract val pack: JurisdictionPack

    @Test
    public fun packHasIds() {
        assertTrue("id is blank", pack.id.isNotBlank())
        assertTrue("apiJurisdiction is blank", pack.apiJurisdiction.isNotBlank())
    }

    @Test
    public fun defaultLanguageIsSupported() {
        val language = pack.language
        assertTrue("no supported languages", language.supportedLanguages.isNotEmpty())
        assertTrue("default language not supported", language.defaultLanguage in language.supportedLanguages)
    }

    @Test
    public fun everySupportedLanguageMapsToItselfWithRegionDropped() {
        pack.language.supportedLanguages.forEach { code ->
            assertEquals("$code", code, pack.language.toApiCode(Locale.forLanguageTag(code.value)))
            assertEquals("$code-ZZ", code, pack.language.toApiCode(Locale.forLanguageTag("${code.value}-ZZ")))
        }
    }

    @Test
    public fun unsupportedLanguageMapsToNull() {
        assertNull(pack.language.toApiCode(Locale.forLanguageTag("qaa")))
    }

    @Test
    public fun ageOfMajorityIsPlausible() {
        val policy = pack.substituteConsent
        assertTrue("age of majority ${policy.ageOfMajority}", policy.ageOfMajority in MIN_MAJORITY..MAX_MAJORITY)
        assertTrue(policy.isMinor(policy.ageOfMajority - 1))
        assertFalse(policy.isMinor(policy.ageOfMajority))
        assertTrue("negative idProofDigitsStored", policy.idProofDigitsStored >= 0)
    }

    @Test
    public fun everyPreScreenAnswerSetHasAKnownRoute() {
        allPreScreens().forEach { answers ->
            val route = pack.consentRouting.route(answers)
            assertTrue("route ${route.id} not in routes", route in pack.consentRouting.routes)
        }
    }

    @Test
    public fun minorsGetAMinorRoute() {
        val route = pack.consentRouting.route(PreScreen(under18 = true))
        assertTrue("route for a minor must be forMinors", route.forMinors)
    }

    @Test
    public fun routesAreWellFormed() {
        val routes = pack.consentRouting.routes
        assertTrue("no route lets anyone consent", routes.any(ConsentRoute::canConsent))
        assertEquals("duplicate route ids", routes.size, routes.map(ConsentRoute::id).toSet().size)
        routes.forEach { route ->
            if (route.canConsent) {
                assertNotNull("${route.id} has no consent mechanism", route.consentMechanism)
            } else {
                assertNull("${route.id} cannot consent but has a mechanism", route.consentMechanism)
                assertTrue("${route.id} cannot consent but asks for details", route.requiredDetails.isEmpty())
            }
            assertTrue(
                "${route.id} lists a detail as both required and optional",
                route.requiredDetails.intersect(route.optionalDetails).isEmpty(),
            )
        }
    }

    @Test
    public fun ageCheckMatchesRouteAudience() {
        val majority = pack.substituteConsent.ageOfMajority
        pack.consentRouting.routes.filter(ConsentRoute::canConsent).forEach { route ->
            assertEquals(route.id, route.forMinors, pack.consentRouting.isConsistentWithAge(route, majority - 1))
            assertEquals(route.id, !route.forMinors, pack.consentRouting.isConsistentWithAge(route, majority))
        }
    }

    @Test
    public fun evidenceSettingsArePossible() {
        val evidence = pack.evidence
        if (evidence.required) {
            assertTrue("minClipSeconds must be positive", evidence.minClipSeconds > 0)
            assertTrue("maxSilenceRatio must be between 0 and 1", evidence.maxSilenceRatio > 0.0)
            assertTrue("maxSilenceRatio must be between 0 and 1", evidence.maxSilenceRatio < 1.0)
        }
        MessageDigest.getInstance(evidence.hashAlgorithm)
    }

    @Test
    public fun consentIsNeverPreTicked() {
        assertFalse("pre-ticked consent is not valid consent", pack.consentCapture.preTickedAllowed)
    }

    @Test
    public fun withdrawalIsAlwaysARight() {
        assertTrue(pack.rights.supports(DataPrincipalRight.WITHDRAWAL))
    }

    @Test
    public fun grievanceSettingsArePossible() {
        val grievance = pack.grievance
        if (grievance.inAppRedressal) {
            assertTrue("no attachment types", grievance.allowedAttachmentTypes.isNotEmpty())
            grievance.allowedAttachmentTypes.forEach { assertTrue("not a MIME type: $it", '/' in it) }
        }
        grievance.responseSlaDays?.let { assertTrue("responseSlaDays must be positive", it > 0) }
    }

    @Test
    public fun identityHasAnOtpChannel() {
        assertTrue(pack.identity.otpChannels.isNotEmpty())
    }

    @Test
    public fun retentionIsUnsetOrPositive() {
        pack.retention.maxCacheAgeDays?.let { assertTrue(it > 0) }
        pack.retention.maxOutboxAgeDays?.let { assertTrue(it > 0) }
    }

    @Test
    public fun dataResidencyNamesRegions() {
        val regions = pack.dataResidency.allowedRegions
        assertTrue("no allowed regions", regions.isNotEmpty())
        regions.forEach { assertTrue("not an ISO 3166 code: $it", REGION_CODE.matches(it)) }
    }

    private fun allPreScreens(): List<PreScreen> {
        val bools = listOf(true, false)
        return buildList {
            bools.forEach { under18 -> add(PreScreen(under18 = under18)) }
            add(PreScreen(under18 = false, needsSupport = true, canDecideWithSupport = true))
            bools.forEach { guardian ->
                add(
                    PreScreen(
                        under18 = false,
                        needsSupport = true,
                        canDecideWithSupport = false,
                        hasLawfulGuardian = guardian,
                    ),
                )
            }
        }
    }

    private companion object {
        const val MIN_MAJORITY = 1
        const val MAX_MAJORITY = 25
        val REGION_CODE = Regex("^[A-Z]{2}$")
    }
}
