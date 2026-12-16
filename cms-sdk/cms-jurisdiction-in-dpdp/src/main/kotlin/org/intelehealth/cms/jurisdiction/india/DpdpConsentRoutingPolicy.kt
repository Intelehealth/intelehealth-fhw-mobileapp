package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.ConsentRoutingPolicy
import org.intelehealth.cms.jurisdiction.PreScreen

internal object DpdpConsentRoutingPolicy : ConsentRoutingPolicy {
    override val routes: Set<ConsentRoute> = DpdpConsentRoutes.ALL

    override fun route(answers: PreScreen): ConsentRoute =
        when {
            answers.under18 -> DpdpConsentRoutes.MINOR
            !answers.needsSupport -> DpdpConsentRoutes.ADULT
            answers.canDecideWithSupport == true -> DpdpConsentRoutes.SUPPORTED_ADULT
            answers.hasLawfulGuardian == true -> DpdpConsentRoutes.LAWFUL_GUARDIAN
            else -> DpdpConsentRoutes.NO_VALID_CONSENT
        }

    override fun isConsistentWithAge(
        route: ConsentRoute,
        age: Int,
    ): Boolean {
        val minor = DpdpSubstituteConsentPolicy.isMinor(age)
        return if (route.forMinors) minor else !minor
    }
}
