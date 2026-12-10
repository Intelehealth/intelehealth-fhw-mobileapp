package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.GrievancePolicy

/** In-app grievance redressal (DPDP Act, Section 13) with PDF, PNG, JPEG or text attachments. */
internal object DpdpGrievancePolicy : GrievancePolicy {
    override val inAppRedressal: Boolean = true

    override val allowedAttachmentTypes: Set<String> =
        setOf("application/pdf", "image/png", "image/jpeg", "text/plain")

    // Open question L2: response time to show users, to be confirmed by legal counsel.
    override val responseSlaDays: Int? = null
}
