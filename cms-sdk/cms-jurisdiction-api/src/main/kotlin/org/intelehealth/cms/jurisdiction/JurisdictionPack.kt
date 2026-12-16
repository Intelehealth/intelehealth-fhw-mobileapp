package org.intelehealth.cms.jurisdiction

/**
 * A country's legal rules. Modules ask the pack instead of hard-coding values.
 * Packs depend only on this module, never on cms-core internals.
 *
 * Each policy answers one legal question. A new country implements all of them;
 * the conformance suite in cms-testing checks that the answers are sane.
 */
public interface JurisdictionPack {
    /** Stable pack id, for example "IN-DPDP". */
    public val id: String

    /** Value sent as `jurisdiction` in consent records. */
    public val apiJurisdiction: String

    public val language: LanguagePolicy
    public val substituteConsent: SubstituteConsentPolicy
    public val consentRouting: ConsentRoutingPolicy
    public val evidence: EvidencePolicy
    public val consentCapture: ConsentCapturePolicy
    public val rights: RightsPolicy
    public val grievance: GrievancePolicy
    public val identity: IdentityPolicy
    public val retention: RetentionPolicy
    public val dataResidency: DataResidencyPolicy
}
