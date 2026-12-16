package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.JurisdictionPack
import org.intelehealth.cms.testing.JurisdictionPackConformanceTest

class DpdpIndiaConformanceTest : JurisdictionPackConformanceTest() {
    override val pack: JurisdictionPack = DpdpIndia
}
