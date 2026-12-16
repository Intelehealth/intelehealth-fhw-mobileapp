package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.GuardianAuthority
import org.intelehealth.cms.jurisdiction.SubstituteConsentPolicy

private const val AGE_OF_MAJORITY = 18
private const val ID_PROOF_DIGITS = 4

/**
 * Under 18: a parent or guardian consents (DPDP Act, Section 9).
 * An adult who cannot decide even with support: a lawful guardian appointed by a
 * court, a designated authority under the RPwD Act, 2016, or a Local Level Committee
 * under the National Trust Act, 1999 (DPDP Rules, Rule 11).
 * Only the document type and its last 4 digits are stored.
 */
internal object DpdpSubstituteConsentPolicy : SubstituteConsentPolicy {
    override val ageOfMajority: Int = AGE_OF_MAJORITY

    override val lawfulGuardianAuthorities: Set<GuardianAuthority> =
        setOf(
            GuardianAuthority.COURT,
            DpdpGuardianAuthorities.RPWD_DESIGNATED_AUTHORITY,
            DpdpGuardianAuthorities.LOCAL_LEVEL_COMMITTEE,
        )

    override val identityCheckRequired: Boolean = true

    override val idProofDigitsStored: Int = ID_PROOF_DIGITS
}
