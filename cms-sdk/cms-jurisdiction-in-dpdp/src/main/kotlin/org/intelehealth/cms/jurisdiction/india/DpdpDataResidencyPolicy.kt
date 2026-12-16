package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.DataResidencyPolicy

/** India-hosted endpoints only, over HTTPS. */
internal object DpdpDataResidencyPolicy : DataResidencyPolicy {
    override val allowedRegions: Set<String> = setOf("IN")
    override val requireHttps: Boolean = true
}
