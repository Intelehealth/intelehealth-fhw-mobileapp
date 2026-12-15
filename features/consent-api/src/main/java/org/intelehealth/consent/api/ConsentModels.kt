package org.intelehealth.consent.api

/**
 * What the app gives the consent plugin at start-up.
 *
 * @param cmsBaseUrl The CMS's own address (https). Not called directly in gateway mode.
 * @param gatewayUrl The Intelehealth backend endpoint that adds the CMS API key and forwards (https).
 * @param fiduciaryId Intelehealth's id in the CMS.
 * @param noticeTexts Plain-text privacy notice per language code ("en", "hi"). Only these
 *   languages are offered on the consent screen.
 * @param defaultLanguage Language selected first; must be a key of [noticeTexts].
 * @param sessionHeaders The app's session headers for gateway calls (called off the main thread).
 * @param linkWriter Stores the consent link on the patient so it syncs to OpenMRS.
 */
class ConsentConfig(
    val cmsBaseUrl: String,
    val gatewayUrl: String,
    val fiduciaryId: String,
    val noticeTexts: Map<String, String>,
    val defaultLanguage: String,
    val sessionHeaders: SessionHeaders,
    val linkWriter: ConsentLinkWriter,
    /** Debug only: answer the SDK's calls on the phone instead of the gateway (no backend yet). */
    val demoGateway: Boolean = false,
)

fun interface SessionHeaders {
    fun headers(): Map<String, String>
}

/**
 * Saves [link] on the patient record so it reaches OpenMRS. Called off the main thread.
 * Return true once saved: only then is the audio deleted from the phone.
 */
fun interface ConsentLinkWriter {
    fun store(link: ConsentLink): Boolean
}

/** The CMS consent a patient's record must point to. */
class ConsentLink(
    val patientUuid: String,
    val consentId: String,
    val policyVersion: String,
    /** Null when the age check did not run before sync. */
    val ageAtConsent: Int?,
    val routeId: String,
)

fun interface ConsentCallback<T> {
    fun onResult(result: T)
}

enum class ConsentOutcome {
    /** Consent recorded; continue registration. */
    ACCEPTED,

    /** The patient declined a purpose that care needs. Nothing was kept. */
    REFUSED,

    /** No one present can give valid consent; guide the patient to a facility. Nothing was kept. */
    NO_VALID_CONSENT,

    /** The health worker left the screen. Nothing was kept. */
    CANCELLED,
}

enum class AgeResult { OK, MISMATCH }

enum class ReconsentResult { NOT_NEEDED, POLICY_CHANGED, REACHED_MAJORITY }
