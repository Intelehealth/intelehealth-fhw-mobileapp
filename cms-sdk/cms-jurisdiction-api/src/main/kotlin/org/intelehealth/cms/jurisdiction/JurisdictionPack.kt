package org.intelehealth.cms.jurisdiction

/**
 * A country's legal rules. Modules ask the pack instead of hard-coding values.
 * Packs depend only on this module, never on cms-core internals.
 *
 * TODO(phase 2): add the policies: LanguagePolicy, SubstituteConsentPolicy,
 * ConsentRoutingPolicy, EvidencePolicy, ConsentCapturePolicy, RightsPolicy,
 * GrievancePolicy, IdentityPolicy, RetentionPolicy, DataResidencyPolicy.
 */
public interface JurisdictionPack {
    /** Stable pack id, for example "IN-DPDP". */
    public val id: String
}
