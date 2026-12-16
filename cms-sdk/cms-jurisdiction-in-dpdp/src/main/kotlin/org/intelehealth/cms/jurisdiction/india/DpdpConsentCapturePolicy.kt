package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.ConsentCapturePolicy

/**
 * Per purpose, nothing pre-ticked (including the required purpose), notice first,
 * re-consent on a new policy version and when a minor turns 18, and withdrawal as
 * easy as giving consent (DPDP Act, Section 6(4)).
 */
internal object DpdpConsentCapturePolicy : ConsentCapturePolicy {
    override val granularPerPurpose: Boolean = true
    override val preTickedAllowed: Boolean = false
    override val noticeBeforeCapture: Boolean = true
    override val reconsentOnPolicyChange: Boolean = true
    override val reconsentOnReachingMajority: Boolean = true
    override val withdrawalAsEasyAsConsent: Boolean = true
}
