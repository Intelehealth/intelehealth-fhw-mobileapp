package org.intelehealth.cms.jurisdiction

/**
 * Turns the pre-screen answers into a consent route: who speaks, which details are
 * captured, and which consent mechanism is recorded.
 */
public interface ConsentRoutingPolicy {
    /** Every route this pack can return. */
    public val routes: Set<ConsentRoute>

    public fun route(answers: PreScreen): ConsentRoute

    /**
     * False when the age entered on the registration form contradicts the route,
     * for example an adult route but an age under 18. The host app must then block
     * saving and restart consent on the right route.
     */
    public fun isConsistentWithAge(
        route: ConsentRoute,
        age: Int,
    ): Boolean
}

/**
 * Answers to the pre-screen questions, asked before any personal details.
 *
 * @param under18 Is the patient a minor?
 * @param needsSupport Does the patient need support to understand or communicate?
 * @param canDecideWithSupport Asked only when [needsSupport] is true.
 * @param hasLawfulGuardian Asked only when [canDecideWithSupport] is false.
 */
public class PreScreen(
    public val under18: Boolean,
    public val needsSupport: Boolean = false,
    public val canDecideWithSupport: Boolean? = null,
    public val hasLawfulGuardian: Boolean? = null,
) {
    init {
        if (!under18 && needsSupport) {
            requireNotNull(canDecideWithSupport) { "canDecideWithSupport is required when needsSupport is true" }
            if (canDecideWithSupport == false) {
                requireNotNull(hasLawfulGuardian) { "hasLawfulGuardian is required when the patient cannot decide" }
            }
        }
    }
}

/**
 * One way consent can be given. A route with no [speaker] means nobody can validly
 * consent: the patient is not registered and nothing is stored.
 *
 * @param id Stable id, e.g. "ADULT".
 * @param speaker Who speaks in the consent recording, or null when nobody can consent.
 * @param consentMechanism Value sent as `consent_mechanism`, e.g. "VOICE_AFFIRMATION".
 * @param requiredDetails Details the health worker must capture before recording.
 * @param optionalDetails Details captured only if available.
 * @param recordsGuardianConsent True when `record_parent_consent` is called before `record_consent`.
 * @param forMinors True when this route is for people under the age of majority.
 */
public class ConsentRoute(
    public val id: String,
    public val speaker: Speaker?,
    public val consentMechanism: String?,
    public val requiredDetails: Set<ConsentDetail> = emptySet(),
    public val optionalDetails: Set<ConsentDetail> = emptySet(),
    public val recordsGuardianConsent: Boolean = false,
    public val forMinors: Boolean = false,
) {
    /** False when nobody can validly consent on this route. */
    public val canConsent: Boolean get() = speaker != null

    override fun equals(other: Any?): Boolean = other is ConsentRoute && other.id == id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = "ConsentRoute($id)"
}

/** Who speaks in the consent recording. Open set. */
@JvmInline
public value class Speaker(
    public val value: String,
) {
    public companion object {
        public val PATIENT: Speaker = Speaker("PATIENT")
        public val PATIENT_WITH_SUPPORTER: Speaker = Speaker("PATIENT_WITH_SUPPORTER")
        public val PARENT_OR_GUARDIAN: Speaker = Speaker("PARENT_OR_GUARDIAN")
        public val LAWFUL_GUARDIAN: Speaker = Speaker("LAWFUL_GUARDIAN")
    }
}

/** A detail captured about the person consenting for, or supporting, the patient. Open set. */
@JvmInline
public value class ConsentDetail(
    public val value: String,
) {
    public companion object {
        public val NAME: ConsentDetail = ConsentDetail("NAME")
        public val RELATIONSHIP: ConsentDetail = ConsentDetail("RELATIONSHIP")
        public val MOBILE: ConsentDetail = ConsentDetail("MOBILE")
        public val ID_PROOF_TYPE: ConsentDetail = ConsentDetail("ID_PROOF_TYPE")
        public val ID_PROOF_LAST_DIGITS: ConsentDetail = ConsentDetail("ID_PROOF_LAST_DIGITS")
        public val VERIFIED_BY: ConsentDetail = ConsentDetail("VERIFIED_BY")
        public val ORDER_ISSUING_BODY: ConsentDetail = ConsentDetail("ORDER_ISSUING_BODY")
        public val ORDER_NUMBER: ConsentDetail = ConsentDetail("ORDER_NUMBER")
        public val ORDER_DATE: ConsentDetail = ConsentDetail("ORDER_DATE")
        public val ORDER_SCOPE: ConsentDetail = ConsentDetail("ORDER_SCOPE")
        public val ORDER_EXPIRY: ConsentDetail = ConsentDetail("ORDER_EXPIRY")
        public val ORDER_PHOTO: ConsentDetail = ConsentDetail("ORDER_PHOTO")
    }
}
