package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.DataPrincipalRight
import org.intelehealth.cms.jurisdiction.RightsPolicy

/**
 * DPDP Act rights: access to a summary of data (Section 11), correction and erasure
 * (Section 12), nomination (Section 14) and withdrawal (Section 6(4)).
 * The Act has no data portability right. Grievance redressal is in GrievancePolicy.
 */
internal object DpdpRightsPolicy : RightsPolicy {
    override val supportedRights: Set<DataPrincipalRight> =
        setOf(
            DataPrincipalRight.ACCESS,
            DataPrincipalRight.CORRECTION,
            DataPrincipalRight.ERASURE,
            DataPrincipalRight.NOMINATION,
            DataPrincipalRight.WITHDRAWAL,
        )
}
