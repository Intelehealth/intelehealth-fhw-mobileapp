package org.intelehealth.app.consent

import android.app.Application
import android.content.ContentValues
import android.util.Log
import androidx.activity.result.ActivityResultCaller
import androidx.activity.result.ActivityResultLauncher
import androidx.core.text.HtmlCompat
import org.intelehealth.app.BuildConfig
import org.intelehealth.app.app.AppConstants
import org.intelehealth.app.app.IntelehealthApplication
import org.intelehealth.app.database.dao.PatientsDAO
import org.intelehealth.app.utilities.ConfigUtils
import org.intelehealth.app.utilities.SessionManager
import org.intelehealth.consent.api.AgeResult
import org.intelehealth.consent.api.ConsentCallback
import org.intelehealth.consent.api.ConsentConfig
import org.intelehealth.consent.api.ConsentLink
import org.intelehealth.consent.api.ConsentOutcome
import org.intelehealth.consent.api.ConsentPlugin
import org.intelehealth.consent.api.ConsentPlugins
import org.intelehealth.consent.api.ReconsentResult
import org.joda.time.LocalDate
import org.joda.time.Years
import java.util.UUID

/**
 * The app's side of DPDP audio consent: starts the plugin, supplies the notice texts and
 * session, and stores the consent link on the patient. Every call is a no-op (or a
 * pass-through result) in flavors that do not bundle the plugin, and while the CMS gateway
 * URL is still a placeholder: then the old consent text screen is used, so registration
 * keeps working until the backend exists (open question B20).
 *
 * TEMPORARY: this HW app integration exists only to test the CMS SDK on a device. It will be
 * reworked when the SDK is integrated for real; the known gaps are marked "TEMP" in
 * the code and listed in cms-sdk/docs/fhw-integration.md ("Known gaps of the test integration").
 */
object ConsentIntegration {
    private const val TAG = "ConsentIntegration"
    private const val DATE_LENGTH = 10 // yyyy-MM-dd

    /** Languages the app has a personal data consent text for in config.json. */
    private val NOTICE_LANGUAGES = listOf("en", "hi")

    /** OpenMRS person attribute types for the link (open question B21: create on the server). */
    const val ATTR_CONSENT_ID = "CMS Consent ID"
    const val ATTR_POLICY_VERSION = "Consent Policy Version"
    const val ATTR_AGE_AT_CONSENT = "Age At Consent"

    /**
     * False while CMS_GATEWAY_URL uses the reserved `.invalid` domain (app/build.gradle), i.e.
     * no backend yet. Setting the real URL switches audio consent on with no other change.
     * Debug builds can also switch it on with the demo gateway (-PcmsDemoGateway=true), which
     * answers the SDK's calls on the phone; see cms-sdk/docs/testing.md.
     */
    private val gatewayConfigured: Boolean =
        BuildConfig.CMS_GATEWAY_URL.isNotBlank() && !BuildConfig.CMS_GATEWAY_URL.contains(".invalid")

    private val available: ConsentPlugin? get() = ConsentPlugins.plugin?.takeIf { gatewayConfigured || BuildConfig.CMS_DEMO_GATEWAY }

    /** Set once the SDK has started; if it fails to start, the old consent screen is used instead. */
    @Volatile
    private var started = false

    private val plugin: ConsentPlugin? get() = available?.takeIf { started }

    @JvmStatic
    val isEnabled: Boolean get() = plugin != null

    /** Call from Application.onCreate, after the session manager is set up. */
    @JvmStatic
    fun initialize(application: Application) {
        val plugin = available ?: return
        val session = SessionManager(application)
        val notices = noticeTexts(application)
        runCatching {
            plugin.initialize(
                application,
                ConsentConfig(
                    cmsBaseUrl = BuildConfig.CMS_BASE_URL,
                    gatewayUrl = BuildConfig.CMS_GATEWAY_URL,
                    fiduciaryId = BuildConfig.CMS_FIDUCIARY_ID,
                    noticeTexts = notices,
                    defaultLanguage = session.appLanguage?.takeIf { it in notices } ?: "en",
                    sessionHeaders = { sessionHeaders(session) },
                    linkWriter = ::storeLink,
                    demoGateway = BuildConfig.CMS_DEMO_GATEWAY,
                ),
            )
            started = true
        }.onFailure { Log.e(TAG, "Consent SDK not started", it) }
    }

    /** A UUID for a patient about to be registered; consent is taken under it first. */
    @JvmStatic
    fun newPatientUuid(): String = UUID.randomUUID().toString()

    /** Registers the consent screen; null when the plugin is not bundled. Call before onStart. */
    @JvmStatic
    fun register(caller: ActivityResultCaller, onOutcome: ConsentCallback<ConsentOutcome>): ActivityResultLauncher<String>? =
        plugin?.let { caller.registerForActivityResult(it.consentContract()) { outcome -> onOutcome.onResult(outcome) } }

    @JvmStatic
    fun checkAge(patientUuid: String, ageYears: Int, callback: ConsentCallback<AgeResult>) {
        plugin?.checkAge(patientUuid, ageYears, callback) ?: callback.onResult(AgeResult.OK)
    }

    @JvmStatic
    fun reconsentNeeded(patientUuid: String, ageYears: Int, callback: ConsentCallback<ReconsentResult>) {
        plugin?.reconsentNeeded(patientUuid, ageYears, callback) ?: callback.onResult(ReconsentResult.NOT_NEEDED)
    }

    /** From sync, once the server has given the patient an OpenMRS ID. */
    @JvmStatic
    fun onOpenmrsIdAssigned(patientUuid: String?, openmrsId: String?) {
        if (patientUuid.isNullOrBlank() || openmrsId.isNullOrBlank()) return
        plugin?.onOpenmrsIdAssigned(patientUuid, openmrsId)
    }

    /**
     * Consent was taken under [fromUuid] but the patient record is [toUuid] (ABHA found an
     * existing patient). The route was chosen before the age was known, so with [checkNow] the
     * existing patient's stored age is checked first and, on a match, the consent is released if
     * the patient already has an OpenMRS ID. Without it (registration opens next, where the age may
     * still change), the consent only moves: registration checks the age and calls [releaseConsent].
     * On a mismatch the consent is discarded and the caller must take it again.
     */
    @JvmStatic
    fun moveConsent(fromUuid: String?, toUuid: String?, checkNow: Boolean, callback: ConsentCallback<AgeResult>) {
        val plugin = plugin
        if (plugin == null || fromUuid.isNullOrBlank() || toUuid.isNullOrBlank()) {
            callback.onResult(AgeResult.OK)
            return
        }
        plugin.moveConsent(fromUuid, toUuid)
        if (checkNow) checkStoredAgeAndRelease(plugin, toUuid, callback) else callback.onResult(AgeResult.OK)
    }

    /**
     * Registration opened for an ABHA-moved consent was left without saving: the consent is checked
     * against the stored age and released, so it does not stay parked for ever (the patient already
     * has an OpenMRS ID, so sync never releases it). On a mismatch it is discarded, as there is no
     * screen left to take it again; the next visit asks for consent. Does nothing without a consent.
     */
    @JvmStatic
    fun releaseIfStoredAgeFits(patientUuid: String?) {
        val plugin = plugin
        if (plugin == null || patientUuid.isNullOrBlank()) return
        checkStoredAgeAndRelease(plugin, patientUuid) { result ->
            if (result != AgeResult.OK) Log.w(TAG, "Moved consent discarded on leaving registration: age mismatch")
        }
    }

    private fun checkStoredAgeAndRelease(
        plugin: ConsentPlugin,
        patientUuid: String,
        callback: ConsentCallback<AgeResult>,
    ) {
        val age = ageYears(patientUuid)
        if (age == null) {
            // Nothing to check against; released anyway, or it would stay parked for ever.
            Log.w(TAG, "Moved consent released without an age check: no date of birth")
            releaseConsent(patientUuid)
            callback.onResult(AgeResult.OK)
            return
        }
        plugin.checkAge(patientUuid, age) { result ->
            if (result == AgeResult.OK) releaseConsent(patientUuid)
            callback.onResult(result)
        }
    }

    /**
     * Releases a consent waiting for [patientUuid] when that patient already has an OpenMRS ID (an
     * existing patient). Call it only after the age check passed; it does nothing otherwise.
     */
    @JvmStatic
    fun releaseConsent(patientUuid: String?) {
        if (patientUuid.isNullOrBlank() || plugin == null) return
        val openmrsId = runCatching { PatientsDAO().getOpenmrsId(patientUuid) }.getOrNull()
        onOpenmrsIdAssigned(patientUuid, openmrsId)
    }

    /** Whole years from the patient's stored date of birth (yyyy-MM-dd), or null if unknown. */
    private fun ageYears(patientUuid: String): Int? =
        runCatching {
            val db = IntelehealthApplication.inteleHealthDatabaseHelper.readableDatabase
            db.rawQuery("SELECT date_of_birth FROM tbl_patient WHERE uuid = ? COLLATE NOCASE", arrayOf(patientUuid))
                .use { if (it.moveToFirst()) it.getString(0) else null }
                ?.take(DATE_LENGTH)
                ?.let { Years.yearsBetween(LocalDate.parse(it), LocalDate.now()).years }
        }.getOrNull()

    // TEMP: read once at app start; a config that arrives later (e.g. first login) is not
    // picked up until the app restarts.
    private fun noticeTexts(application: Application): Map<String, String> {
        val config = ConfigUtils(application)
        return NOTICE_LANGUAGES
            .associateWith { language ->
                val html = runCatching { config.getPersonalDataConsentText(language) }.getOrNull().orEmpty()
                HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
            }.filterValues { it.isNotEmpty() }
    }

    // The gateway's auth contract is not settled yet (open question B20); the app's JWT for now.
    private fun sessionHeaders(session: SessionManager): Map<String, String> =
        session.jwtAuthToken
            ?.takeIf { it.isNotBlank() }
            ?.let { mapOf("Authorization" to "Bearer $it") }
            .orEmpty()

    /**
     * Saves the link as patient attributes and marks the patient for sync. False when the
     * attribute types are not on this device yet: the audio then stays on the phone.
     */
    private fun storeLink(link: ConsentLink): Boolean {
        val dao = PatientsDAO()
        val values =
            mapOf(
                ATTR_CONSENT_ID to link.consentId,
                ATTR_POLICY_VERSION to link.policyVersion,
                // No age from the check (e.g. it was skipped): the age now, which can be a little later
                // than at consent, rather than leaving the age of an earlier consent on the patient.
                ATTR_AGE_AT_CONSENT to (link.ageAtConsent ?: ageYears(link.patientUuid))?.toString(),
            )
        val types = values.mapKeys { (name, _) -> dao.getUuidForAttribute(name) }
        if (types.keys.any { it.isNullOrBlank() }) {
            Log.w(TAG, "Consent attribute types missing on this device; link not stored yet")
            return false
        }
        val db = IntelehealthApplication.inteleHealthDatabaseHelper.writableDatabase
        db.beginTransaction()
        try {
            types.forEach { (typeUuid, value) ->
                db.delete(
                    "tbl_patient_attribute",
                    "patientuuid = ? AND person_attribute_type_uuid = ?",
                    arrayOf(link.patientUuid, typeUuid),
                )
                // Still no value (no date of birth): the earlier consent's value must not stay here.
                if (value == null) return@forEach
                val row =
                    ContentValues().apply {
                        put("uuid", UUID.randomUUID().toString())
                        put("person_attribute_type_uuid", typeUuid)
                        put("patientuuid", link.patientUuid)
                        put("value", value)
                        put("modified_date", AppConstants.dateAndTimeUtils.currentDateTime())
                        put("sync", false)
                    }
                db.insertOrThrow("tbl_patient_attribute", null, row)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        dao.updatePatientSyncValue(link.patientUuid)
        return true
    }
}
