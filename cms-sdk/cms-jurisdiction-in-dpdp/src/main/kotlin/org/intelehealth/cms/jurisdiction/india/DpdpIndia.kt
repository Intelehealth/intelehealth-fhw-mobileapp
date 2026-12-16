package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.ConsentCapturePolicy
import org.intelehealth.cms.jurisdiction.ConsentRoutingPolicy
import org.intelehealth.cms.jurisdiction.DataResidencyPolicy
import org.intelehealth.cms.jurisdiction.EvidencePolicy
import org.intelehealth.cms.jurisdiction.GrievancePolicy
import org.intelehealth.cms.jurisdiction.IdentityPolicy
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import org.intelehealth.cms.jurisdiction.LanguagePolicy
import org.intelehealth.cms.jurisdiction.RetentionPolicy
import org.intelehealth.cms.jurisdiction.RightsPolicy
import org.intelehealth.cms.jurisdiction.SubstituteConsentPolicy

/**
 * India: Digital Personal Data Protection Act, 2023 and DPDP Rules, 2025.
 *
 * Values come from the CMP Android SDK architecture doc (DPDP column) and the
 * Audio Consent Capture Workflow. Assumptions still open are listed in
 * docs/open-questions.md.
 */
public object DpdpIndia : JurisdictionPack {
    override val id: String = "IN-DPDP"

    // Open question B14: confirm the value the CMS expects in `jurisdiction`.
    override val apiJurisdiction: String = "IN"

    override val language: LanguagePolicy = DpdpLanguagePolicy
    override val substituteConsent: SubstituteConsentPolicy = DpdpSubstituteConsentPolicy
    override val consentRouting: ConsentRoutingPolicy = DpdpConsentRoutingPolicy
    override val evidence: EvidencePolicy = DpdpEvidencePolicy
    override val consentCapture: ConsentCapturePolicy = DpdpConsentCapturePolicy
    override val rights: RightsPolicy = DpdpRightsPolicy
    override val grievance: GrievancePolicy = DpdpGrievancePolicy
    override val identity: IdentityPolicy = DpdpIdentityPolicy
    override val retention: RetentionPolicy = DpdpRetentionPolicy
    override val dataResidency: DataResidencyPolicy = DpdpDataResidencyPolicy
}
