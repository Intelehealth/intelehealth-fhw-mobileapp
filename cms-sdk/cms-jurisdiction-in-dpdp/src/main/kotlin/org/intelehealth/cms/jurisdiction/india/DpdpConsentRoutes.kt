package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.jurisdiction.ConsentRoute
import org.intelehealth.cms.jurisdiction.Speaker

/** The five pre-screen routes of the Audio Consent Capture Workflow. */
public object DpdpConsentRoutes {
    /** Adult, no support needed: the patient consents. */
    public val ADULT: ConsentRoute =
        ConsentRoute(
            id = "ADULT",
            speaker = Speaker.PATIENT,
            consentMechanism = "VOICE_AFFIRMATION",
        )

    /** Under 18: a parent or guardian consents after an ID check. */
    public val MINOR: ConsentRoute =
        ConsentRoute(
            id = "MINOR",
            speaker = Speaker.PARENT_OR_GUARDIAN,
            consentMechanism = "PARENT_VOICE_AFFIRMATION",
            requiredDetails =
                setOf(
                    ConsentDetail.NAME,
                    ConsentDetail.RELATIONSHIP,
                    ConsentDetail.ID_PROOF_TYPE,
                    ConsentDetail.ID_PROOF_LAST_DIGITS,
                    ConsentDetail.VERIFIED_BY,
                ),
            optionalDetails = setOf(ConsentDetail.MOBILE),
            recordsGuardianConsent = true,
            forMinors = true,
        )

    /**
     * Route 1: adult who needs support and can decide with it. The patient consents;
     * a supporter may help. Open question P6: supporter details are optional here.
     */
    public val SUPPORTED_ADULT: ConsentRoute =
        ConsentRoute(
            id = "SUPPORTED_ADULT",
            speaker = Speaker.PATIENT_WITH_SUPPORTER,
            consentMechanism = "SUPPORTED_VOICE_AFFIRMATION",
            optionalDetails = setOf(ConsentDetail.NAME, ConsentDetail.RELATIONSHIP),
        )

    /** Route 2: adult who cannot decide even with support and has a lawful guardian. */
    public val LAWFUL_GUARDIAN: ConsentRoute =
        ConsentRoute(
            id = "LAWFUL_GUARDIAN",
            speaker = Speaker.LAWFUL_GUARDIAN,
            consentMechanism = "GUARDIAN_VOICE_AFFIRMATION",
            requiredDetails =
                setOf(
                    ConsentDetail.NAME,
                    ConsentDetail.ID_PROOF_TYPE,
                    ConsentDetail.ID_PROOF_LAST_DIGITS,
                    ConsentDetail.ORDER_ISSUING_BODY,
                    ConsentDetail.ORDER_NUMBER,
                    ConsentDetail.ORDER_DATE,
                    ConsentDetail.ORDER_EXPIRY,
                    ConsentDetail.VERIFIED_BY,
                    ConsentDetail.ORDER_PHOTO,
                ),
            optionalDetails = setOf(ConsentDetail.ORDER_SCOPE),
            recordsGuardianConsent = true,
        )

    /**
     * Adult who cannot decide even with support and has no lawful guardian.
     * Nobody can consent: the patient is not registered and nothing is stored.
     */
    public val NO_VALID_CONSENT: ConsentRoute =
        ConsentRoute(
            id = "NO_VALID_CONSENT",
            speaker = null,
            consentMechanism = null,
        )

    internal val ALL: Set<ConsentRoute> = setOf(ADULT, MINOR, SUPPORTED_ADULT, LAWFUL_GUARDIAN, NO_VALID_CONSENT)
}
