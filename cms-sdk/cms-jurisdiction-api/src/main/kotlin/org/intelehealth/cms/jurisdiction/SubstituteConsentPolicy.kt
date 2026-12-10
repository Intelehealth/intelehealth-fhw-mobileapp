package org.intelehealth.cms.jurisdiction

/** Who may consent for someone else, and what must be verified first. */
public interface SubstituteConsentPolicy {
    /** Age from which a person gives their own consent. */
    public val ageOfMajority: Int

    /** Authorities whose appointment makes someone a lawful guardian of an adult. */
    public val lawfulGuardianAuthorities: Set<GuardianAuthority>

    /** Must the health worker check the substitute's identity document before consent? */
    public val identityCheckRequired: Boolean

    /**
     * How many trailing characters of the identity document number may be stored.
     * The UI must refuse more.
     */
    public val idProofDigitsStored: Int

    public fun isMinor(age: Int): Boolean = age < ageOfMajority
}

/** Body that can appoint a lawful guardian. Open set: countries add their own. */
@JvmInline
public value class GuardianAuthority(
    public val value: String,
) {
    public companion object {
        public val COURT: GuardianAuthority = GuardianAuthority("COURT")
    }
}
