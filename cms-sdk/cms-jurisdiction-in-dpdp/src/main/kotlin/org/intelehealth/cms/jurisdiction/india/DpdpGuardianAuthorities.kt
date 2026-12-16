package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.GuardianAuthority

/** India-specific bodies that can appoint a lawful guardian (DPDP Rules, Rule 11). */
public object DpdpGuardianAuthorities {
    /** Designated authority under the Rights of Persons with Disabilities Act, 2016. */
    public val RPWD_DESIGNATED_AUTHORITY: GuardianAuthority = GuardianAuthority("RPWD_DESIGNATED_AUTHORITY")

    /** Local Level Committee under the National Trust Act, 1999. */
    public val LOCAL_LEVEL_COMMITTEE: GuardianAuthority = GuardianAuthority("LOCAL_LEVEL_COMMITTEE")
}
