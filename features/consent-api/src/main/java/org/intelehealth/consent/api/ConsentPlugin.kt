package org.intelehealth.consent.api

import android.app.Application
import androidx.activity.result.contract.ActivityResultContract

/**
 * Everything the app needs from DPDP audio consent (CMS SDK).
 *
 * The app never references the implementation module directly; it obtains an
 * instance through [ConsentPlugins.plugin], which is null when the module is not
 * bundled in the current flavor. Then the app keeps its old consent screen.
 *
 * Calls are made on the main thread; callbacks arrive on the main thread.
 */
interface ConsentPlugin {

    /** Starts the SDK. Call once, from Application.onCreate. */
    fun initialize(application: Application, config: ConsentConfig)

    /**
     * Opens the consent screens for the patient with this UUID. For a new patient, generate the
     * UUID first and register the patient under it, so the consent and its audio belong to them.
     */
    fun consentContract(): ActivityResultContract<String, ConsentOutcome>

    /**
     * After the registration form: checks the age entered against the route consent was
     * taken on. On [AgeResult.MISMATCH] the consent is discarded; take it again.
     * Patients with no pending consent always get [AgeResult.OK].
     */
    fun checkAge(patientUuid: String, ageYears: Int, callback: ConsentCallback<AgeResult>)

    /** Sync returned the patient's OpenMRS ID: the queued consent and audio can now go to the CMS. */
    fun onOpenmrsIdAssigned(patientUuid: String, openmrsId: String)

    /** The consent was taken under a UUID that ended up on another patient record. */
    fun moveConsent(fromPatientUuid: String, toPatientUuid: String)

    /** Before a visit: whether consent must be taken again. */
    fun reconsentNeeded(patientUuid: String, ageYears: Int, callback: ConsentCallback<ReconsentResult>)
}
