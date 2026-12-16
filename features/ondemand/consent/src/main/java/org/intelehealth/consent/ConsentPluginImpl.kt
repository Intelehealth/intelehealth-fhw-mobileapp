package org.intelehealth.consent

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.result.contract.ActivityResultContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intelehealth.cms.consent.api.AgeCheck
import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.consent.api.ConsentSynced
import org.intelehealth.cms.consent.api.ReconsentReason
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.Environment
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.policy.api.PolicyModule
import org.intelehealth.cms.ui.consent.ConsentFlowContract
import org.intelehealth.cms.ui.consent.ConsentFlowRequest
import org.intelehealth.cms.ui.consent.ConsentFlowResult
import org.intelehealth.consent.api.AgeResult
import org.intelehealth.consent.api.ConsentCallback
import org.intelehealth.consent.api.ConsentConfig
import org.intelehealth.consent.api.ConsentLink
import org.intelehealth.consent.api.ConsentOutcome
import org.intelehealth.consent.api.ConsentPlugin
import org.intelehealth.consent.api.ReconsentResult
import org.json.JSONArray
import org.json.JSONObject

/** Loaded by class name from [org.intelehealth.consent.api.ConsentPlugins]. */
class ConsentPluginImpl : ConsentPlugin {
    // A failure in background work (e.g. the SDK database cannot be opened) is logged, never a crash.
    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate +
                CoroutineExceptionHandler { _, e -> Log.e(TAG, "Consent task failed (${e::class.java.simpleName})") },
        )
    private lateinit var config: ConsentConfig
    private lateinit var store: ConsentLinkStore

    private val cms: IntelehealthCms get() = IntelehealthCms.get()
    private val consent: ConsentModule get() = cms.require(ConsentModule::class)

    override fun initialize(application: Application, config: ConsentConfig) {
        if (::config.isInitialized) return
        this.config = config
        store = ConsentLinkStore(application)
        val json = bundledConfig(config)
        IntelehealthCms.initialize(application) {
            environment = Environment.Production(config.cmsBaseUrl, REGION)
            fiduciaryId = config.fiduciaryId
            jurisdiction = DpdpIndia
            auth =
                AuthMode.Gateway(config.gatewayUrl) {
                    withContext(Dispatchers.IO) { config.sessionHeaders.headers() }
                }
            this.config { bundledJson = json }
            // Debug builds with the demo gateway switched on answer calls on the phone.
            if (config.demoGateway) demoHttpEngine()?.let { engine -> services { http = engine } }
        }
        // Subscribed before returning, so no ConsentSynced from this process is missed.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            cms.events.filterIsInstance<ConsentSynced>().collect(::onSynced)
        }
        // Refresh the cached policy for offline registrations and re-consent checks.
        scope.launch { cms.moduleOrNull(PolicyModule::class)?.activePolicy(refresh = true) }
    }

    override fun consentContract(): ActivityResultContract<String, ConsentOutcome> =
        object : ActivityResultContract<String, ConsentOutcome>() {
            private val screen = ConsentFlowContract()

            override fun createIntent(context: Context, input: String): Intent {
                store.pendingPatient = input
                return screen.createIntent(context, ConsentFlowRequest(input))
            }

            override fun parseResult(resultCode: Int, intent: Intent?): ConsentOutcome {
                val patientUuid = store.pendingPatient
                store.pendingPatient = null
                return when (val result = screen.parseResult(resultCode, intent)) {
                    is ConsentFlowResult.Accepted -> {
                        patientUuid?.let {
                            store.accepted(it, result.sessionId, result.routeId, result.policyVersion)
                        }
                        ConsentOutcome.ACCEPTED
                    }
                    ConsentFlowResult.Refused -> ConsentOutcome.REFUSED
                    ConsentFlowResult.NoValidConsent -> ConsentOutcome.NO_VALID_CONSENT
                    ConsentFlowResult.Cancelled -> ConsentOutcome.CANCELLED
                }
            }
        }

    override fun checkAge(patientUuid: String, ageYears: Int, callback: ConsentCallback<AgeResult>) {
        val entry = store.get(patientUuid)?.takeUnless { it.bound }
            ?: return callback.onResult(AgeResult.OK)
        scope.launch {
            // A thrown error (e.g. the SDK database cannot be opened) still answers, so the screen
            // waiting on this callback is never stuck; it is treated like a failed check.
            val result =
                try {
                    ageCheck(patientUuid, entry.sessionId, ageYears)
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    Log.w(TAG, "Age check skipped (${e::class.java.simpleName})")
                    AgeResult.OK
                }
            callback.onResult(result)
        }
    }

    private suspend fun ageCheck(patientUuid: String, sessionId: String, ageYears: Int): AgeResult =
        when (val checked = consent.checkAge(sessionId, ageYears)) {
            is CmsResult.Success ->
                when (val check = checked.value) {
                    is AgeCheck.Mismatch -> {
                        // Discarded: the patient keeps any consent they had before this one. Not
                        // discarded (the CMS already recorded it): the entry stays, so that consent
                        // is still linked and can be withdrawn; a new one is taken either way.
                        if (check.discarded) {
                            store.discardLatest(patientUuid)
                        } else {
                            // Recorded means released: marked so, it is kept aside when a new one comes.
                            Log.w(TAG, "Age mismatch on a consent already recorded; kept for withdrawal")
                            store.update(patientUuid) { it.copyWith(bound = true) }
                        }
                        AgeResult.MISMATCH
                    }
                    else -> {
                        store.update(patientUuid) { it.copyWith(ageAtConsent = ageYears) }
                        AgeResult.OK
                    }
                }
            // The session is gone (e.g. already discarded); nothing left to check.
            is CmsResult.Failure -> AgeResult.OK.also { Log.w(TAG, "Age check skipped: ${checked.error}") }
        }

    override fun onOpenmrsIdAssigned(patientUuid: String, openmrsId: String) {
        val entry = store.get(patientUuid)?.takeUnless { it.bound } ?: return
        if (openmrsId.isBlank()) return
        scope.launch {
            when (val bound = consent.bindPatient(entry.sessionId, openmrsId)) {
                is CmsResult.Success -> {
                    store.released(patientUuid)
                    cms.syncNow()
                }
                is CmsResult.Failure -> Log.w(TAG, "Consent not released for sync: ${bound.error}")
            }
        }
    }

    override fun moveConsent(fromPatientUuid: String, toPatientUuid: String) {
        if (fromPatientUuid != toPatientUuid) store.move(fromPatientUuid, toPatientUuid)
    }

    override fun reconsentNeeded(patientUuid: String, ageYears: Int, callback: ConsentCallback<ReconsentResult>) {
        // Patients registered before audio consent have no entry; see open question P14.
        // TEMP: policy version and age at consent come from this phone's ConsentLinkStore, not
        // from the patient's OpenMRS attributes, so they are lost after a reinstall or for patients
        // synced from another phone. Rework: read them from the patient attributes.
        val entry = store.get(patientUuid) ?: return callback.onResult(ReconsentResult.NOT_NEEDED)
        scope.launch {
            // A thrown error (e.g. the SDK database cannot be opened) still answers, so starting a
            // visit is never stuck; the check is skipped as if no re-consent were needed.
            val result =
                try {
                    reconsentReason(entry, ageYears)
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    Log.w(TAG, "Re-consent check skipped (${e::class.java.simpleName})")
                    ReconsentResult.NOT_NEEDED
                }
            callback.onResult(result)
        }
    }

    private suspend fun reconsentReason(entry: ConsentLinkStore.Entry, ageYears: Int): ReconsentResult {
        val latest = cms.moduleOrNull(PolicyModule::class)?.cachedPolicy()?.version ?: entry.policyVersion
        val reason =
            consent.reconsentNeeded(
                policyVersionAtConsent = entry.policyVersion,
                latestPolicyVersion = latest,
                ageAtConsent = entry.ageAtConsent ?: ageYears,
                ageNow = ageYears,
            )
        return when (reason) {
            ReconsentReason.POLICY_CHANGED -> ReconsentResult.POLICY_CHANGED
            ReconsentReason.REACHED_MAJORITY -> ReconsentResult.REACHED_MAJORITY
            else -> ReconsentResult.NOT_NEEDED
        }
    }

    /**
     * The CMS recorded the consent: store the link on the patient, then let the SDK delete the audio.
     *
     * TEMP: no retry. If storing the link fails (always today: attribute types missing,
     * B21) or the event fires while nothing listens, the link is never written and the audio is
     * never deleted. Rework: at start and after login, retry each of consent.unlinkedConsents().
     */
    private suspend fun onSynced(event: ConsentSynced) {
        val entry = store.bySession(event.sessionId) ?: return
        val ageAtConsent = event.ageAtConsent ?: entry.ageAtConsent
        // Updated where it is kept: the patient's current entry, or an older consent replaced before it synced.
        store.updateSession(event.sessionId) {
            it.copyWith(consentId = event.consentId, policyVersion = event.policyVersion, ageAtConsent = ageAtConsent)
        }
        val link = ConsentLink(entry.patientUuid, event.consentId, event.policyVersion, ageAtConsent, event.routeId)
        // An older consent must not overwrite the link of a newer one already stored on the patient;
        // the CMS has its record, so only its local copy is released.
        val current = store.get(entry.patientUuid)
        val superseded = current != null && current.sessionId != entry.sessionId && current.linked
        val saved =
            superseded ||
                withContext(Dispatchers.IO) {
                    runCatching { config.linkWriter.store(link) }
                        .onFailure { Log.e(TAG, "Consent link not saved", it) }
                        .getOrDefault(false)
                }
        // Without the link in OpenMRS the audio is the only record of consent, so it stays.
        if (!saved) return
        when (val confirmed = consent.confirmLinked(event.consentId)) {
            is CmsResult.Success -> store.updateSession(event.sessionId) { it.copyWith(linked = true) }
            is CmsResult.Failure -> Log.w(TAG, "Link not confirmed: ${confirmed.error}")
        }
    }

    private companion object {
        const val TAG = "ConsentPlugin"
        const val REGION = "IN"

        /** Languages, default and notice texts, as the SDK's bundled config layer. */
        fun bundledConfig(config: ConsentConfig): String {
            val notices = config.noticeTexts.filterValues { it.isNotBlank() }
            val languages = notices.keys.ifEmpty { setOf(config.defaultLanguage) }
            val default = config.defaultLanguage.takeIf { it in languages } ?: languages.first()
            val notice = JSONObject().apply { notices.forEach { (language, text) -> put(language, text) } }
            return JSONObject()
                .put("languages", JSONObject().put("allowed", JSONArray(languages.toList())).put("default", default))
                .put("consent", JSONObject().put("notice", notice))
                .toString()
        }
    }
}
