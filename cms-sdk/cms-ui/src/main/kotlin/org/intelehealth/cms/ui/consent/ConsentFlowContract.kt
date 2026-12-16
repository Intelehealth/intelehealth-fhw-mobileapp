package org.intelehealth.cms.ui.consent

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import org.intelehealth.cms.ui.internal.consent.ConsentActivity

/**
 * Opens the assisted consent screens (pre-screen, language, notice, details, recording,
 * purposes) as one Activity. Works from Kotlin, Java and React Native host code.
 *
 * ```
 * val consent = registerForActivityResult(ConsentFlowContract()) { result ->
 *     if (result is ConsentFlowResult.Accepted) keepWithPatient(result.sessionId)
 * }
 * consent.launch(ConsentFlowRequest(patientUuid))
 * ```
 *
 * After registration call `ConsentModule.checkAge(sessionId, age)`, then
 * `ConsentModule.bindPatient(sessionId, openmrsId)` once sync returns the OpenMRS ID.
 */
public class ConsentFlowContract : ActivityResultContract<ConsentFlowRequest, ConsentFlowResult>() {
    override fun createIntent(
        context: Context,
        input: ConsentFlowRequest,
    ): Intent = ConsentActivity.intent(context, input.patientUuid)

    override fun parseResult(
        resultCode: Int,
        intent: Intent?,
    ): ConsentFlowResult {
        if (resultCode != Activity.RESULT_OK || intent == null) return ConsentFlowResult.Cancelled
        return when (intent.getStringExtra(EXTRA_OUTCOME)) {
            OUTCOME_ACCEPTED ->
                ConsentFlowResult.Accepted(
                    sessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty(),
                    routeId = intent.getStringExtra(EXTRA_ROUTE_ID).orEmpty(),
                    policyVersion = intent.getStringExtra(EXTRA_POLICY_VERSION).orEmpty(),
                )
            OUTCOME_REFUSED -> ConsentFlowResult.Refused
            OUTCOME_NO_VALID_CONSENT -> ConsentFlowResult.NoValidConsent
            else -> ConsentFlowResult.Cancelled
        }
    }

    internal companion object {
        const val EXTRA_OUTCOME = "org.intelehealth.cms.ui.consent.OUTCOME"
        const val EXTRA_SESSION_ID = "org.intelehealth.cms.ui.consent.SESSION_ID"
        const val EXTRA_ROUTE_ID = "org.intelehealth.cms.ui.consent.ROUTE_ID"
        const val EXTRA_POLICY_VERSION = "org.intelehealth.cms.ui.consent.POLICY_VERSION"
        const val OUTCOME_ACCEPTED = "accepted"
        const val OUTCOME_REFUSED = "refused"
        const val OUTCOME_NO_VALID_CONSENT = "no_valid_consent"
        const val OUTCOME_CANCELLED = "cancelled"
    }
}

/** [patientUuid] is the patient's local UUID, used in the evidence object keys. */
public class ConsentFlowRequest(
    public val patientUuid: String,
)

public sealed class ConsentFlowResult {
    /**
     * Consent was accepted and queued, parked until the OpenMRS ID exists. Keep
     * [sessionId] with the local patient for checkAge and bindPatient.
     */
    public class Accepted internal constructor(
        public val sessionId: String,
        public val routeId: String,
        public val policyVersion: String,
    ) : ConsentFlowResult() {
        override fun toString(): String = "Accepted($sessionId, $routeId)"
    }

    /** The patient (or parent, guardian) declined a required purpose. Nothing was kept. */
    public object Refused : ConsentFlowResult()

    /** No one can give valid consent; guide the patient to a facility. Nothing was kept. */
    public object NoValidConsent : ConsentFlowResult()

    /** The health worker left the flow. Nothing was kept. */
    public object Cancelled : ConsentFlowResult()
}
