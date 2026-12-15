package org.intelehealth.app.activities.onboarding

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.View
import android.webkit.WebView
import android.widget.ImageView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intelehealth.abdm.api.AbdmFlow
import org.intelehealth.abdm.api.AbdmFlowResult
import org.intelehealth.abdm.api.AbdmNavigation
import org.intelehealth.abdm.api.AbdmPlugins
import org.intelehealth.abdm.api.AbhaChoiceCallbacks
import org.intelehealth.app.R
import org.intelehealth.app.activities.patientDetailActivity.PatientDetailActivity2
import org.intelehealth.app.app.AppConstants
import org.intelehealth.app.app.IntelehealthApplication
import org.intelehealth.app.consent.ConsentIntegration
import org.intelehealth.consent.api.AgeResult
import org.intelehealth.consent.api.ConsentOutcome
import org.intelehealth.app.database.dao.ImagesPushDAO
import org.intelehealth.app.database.dao.SyncDAO
import org.intelehealth.app.syncModule.SyncUtils
import org.intelehealth.app.ui.patient.activity.PatientRegistrationActivity
import org.intelehealth.app.ui.patient.data.PatientRepository
import org.intelehealth.app.utilities.BundleKeys
import org.intelehealth.app.utilities.ConfigUtils
import org.intelehealth.app.utilities.DialogUtils
import org.intelehealth.app.utilities.NetworkConnection
import org.intelehealth.app.utilities.SessionManager
import org.intelehealth.app.utilities.WebViewStatus
import org.intelehealth.config.room.ConfigDatabase
import java.util.Locale


class PersonalConsentActivity : AppCompatActivity(), WebViewStatus, AbhaChoiceCallbacks {
    private var personal_consent_string = ""
    private var webView: WebView? = null
    var ivBack: ImageView? = null
    private val context: Context = this
    private var sessionManager: SessionManager? = null
    private var loadingDialog: AlertDialog? = null

    /**
     * Server config flag `abha_section`; ABHA is offered only when this is on AND the module is
     * bundled. Null until Room delivers it; [abhaSection] reads it directly if Accept comes first.
     */
    private var abhaSectionActive: Boolean? = null

    /** The new patient's UUID when audio consent (CMS SDK) is used; registration uses the same one. */
    private var consentPatientUuid: String? = null

    private val consentLauncher = ConsentIntegration.register(this) { outcome ->
        when (outcome) {
            ConsentOutcome.ACCEPTED -> acceptCon(null)
            ConsentOutcome.REFUSED, ConsentOutcome.NO_VALID_CONSENT -> declineCon(null)
            else -> finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_CONSENT_PATIENT_UUID, consentPatientUuid)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_personal_consent)
        //  mIntentFrom = getIntent().getIntExtra("IntentFrom", 0);
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars =
            true

        window.statusBarColor = Color.WHITE

        ConfigDatabase.getInstance(this).featureActiveStatusDao()
            .getFeatureActiveStatusLiveRecord()
            .observe(this) { abhaSectionActive = it?.activeStatusAbha == true }

        // Audio consent replaces the consent text and buttons when the module is bundled.
        // TEMP: the old layout (empty text, Accept/Decline) stays visible and tappable
        // behind the consent flow; tapping Accept before it opens skips audio consent.
        // Rework: hide the old layout in this mode.
        consentLauncher?.let { launcher ->
            consentPatientUuid = savedInstanceState?.getString(KEY_CONSENT_PATIENT_UUID)
            if (consentPatientUuid == null) {
                val uuid = ConsentIntegration.newPatientUuid()
                consentPatientUuid = uuid
                launcher.launch(uuid)
            }
            return
        }

        ivBack = findViewById(R.id.iv_back_arrow_terms)
        webView = findViewById(R.id.consent_webview)
        sessionManager = SessionManager(context)

        webView?.webViewClient = GenericWebViewClient(this)

        loadingDialog = DialogUtils().showCommonLoadingDialog(
            this,
            getString(R.string.loading),
            getString(R.string.please_wait)
        )

        ivBack?.setOnClickListener { v: View? -> finish() }

        Thread {
            var text: String?
            text =
                "<html><body style='color:black;font-size: 0.8em;' >" //style='text-align:justify;text-justify: inter-word;'

            text += ConfigUtils(this).getPersonalDataConsentText(sessionManager?.appLanguage)
            text += "</body></html>"

            runOnUiThread {
                webView?.loadDataWithBaseURL(
                    null,
                    text,
                    "text/html",
                    "utf-8",
                    null
                )
            }
        }.start()

    }

    private val abdmLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { contractResult ->
            if (contractResult.resultCode != RESULT_OK) return@registerForActivityResult
            val result = AbdmPlugins.plugin?.parseResult(contractResult.data)
                ?: return@registerForActivityResult

            if (result.syncRequired) SyncUtils.syncOnServer()

            val existing = result.patientUuid
            val next = when (result.navigation) {
                AbdmNavigation.PATIENT_REGISTRATION -> {
                    val intent = Intent(context, PatientRegistrationActivity::class.java)
                    intent.putExtra(AbdmFlowResult.EXTRA, result)
                    if (existing != null) {
                        intent.putExtra(BundleKeys.PATIENT_UUID, existing)
                    } else {
                        consentPatientUuid?.let { intent.putExtra(PatientRegistrationActivity.NEW_PATIENT_UUID, it) }
                    }
                    intent
                }

                AbdmNavigation.PATIENT_DETAILS ->
                    Intent(context, PatientDetailActivity2::class.java).putExtra("patientUuid", existing)
            }

            if (existing == null) {
                startActivity(next)
                finish()
                return@registerForActivityResult
            }
            // ABHA found an existing patient: the consent moves to them. Going to details, their stored
            // age is checked now; going to registration (edit mode), it is checked there on save.
            val checkNow = result.navigation == AbdmNavigation.PATIENT_DETAILS
            ConsentIntegration.moveConsent(consentPatientUuid, existing, checkNow) { age ->
                if (isFinishing || isDestroyed) return@moveConsent
                if (age == AgeResult.OK) {
                    startActivity(next)
                    finish()
                } else {
                    showAgeMismatch()
                }
            }
        }

    /**
     * The consent was discarded because the existing patient's age does not fit its route. It is
     * taken again from the start; ABHA then finds the same patient and the age is checked again.
     */
    private fun showAgeMismatch() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.consent_age_mismatch_title)
            .setMessage(R.string.consent_age_mismatch_message)
            .setCancelable(false)
            .setPositiveButton(R.string.consent_take_again) { _, _ -> takeConsentAgain() }
            .show()
    }

    private fun takeConsentAgain() {
        val launcher = consentLauncher ?: return finish()
        val uuid = ConsentIntegration.newPatientUuid()
        consentPatientUuid = uuid
        launcher.launch(uuid)
    }

    fun declineCon(view: View?) {
        setResult(AppConstants.PERSONAL_CONSENT_DECLINE)
        finish()
    }

    fun acceptCon(view: View?) {
        lifecycleScope.launch {
            val plugin = AbdmPlugins.plugin
            if (plugin != null && AbdmPlugins.isEnabled(abhaSection())) {
                plugin.showAbhaChoice(this@PersonalConsentActivity, this@PersonalConsentActivity)
            } else {
                onContinueWithoutAbha()
            }
        }
    }

    /** The `abha_section` flag, read now if the live value has not arrived yet (e.g. a fast tap). */
    private suspend fun abhaSection(): Boolean =
        abhaSectionActive ?: withContext(Dispatchers.IO) {
            runCatching {
                ConfigDatabase.getInstance(this@PersonalConsentActivity).featureActiveStatusDao()
                    .getRecord().activeStatusAbha == true
            }.getOrDefault(false)
        }.also { abhaSectionActive = it }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(setLocale(newBase))
    }

    fun setLocale(context: Context): Context? {
        val sessionManager1 = SessionManager(context)
        val appLanguage = sessionManager1.appLanguage
        val res = context.resources
        val conf = res.configuration
        val locale = Locale(appLanguage)
        Locale.setDefault(locale)
        conf.setLocale(locale)
        context.createConfigurationContext(conf)
        val dm = res.displayMetrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            conf.setLocales(LocaleList(locale))
        } else {
            conf.setLocale(locale)
        }
        res.displayMetrics.setTo(dm)
        res.configuration.setTo(conf)
        return context
    }

    override fun onPageStarted() {
        loadingDialog?.show()
    }

    override fun onPageFinish() {
        loadingDialog?.dismiss()
    }

    override fun onPageError(error: String) {
        loadingDialog?.dismiss()
    }

    override fun onVerifyAbha() {
        AbdmPlugins.plugin?.startFlow(this, AbdmFlow.VERIFY_ABHA, abdmLauncher)
    }

    override fun onCreateAbha() {
        AbdmPlugins.plugin?.startFlow(this, AbdmFlow.CREATE_ABHA, abdmLauncher)
    }

    override fun onContinueWithoutAbha() {
        val uuid = consentPatientUuid
        if (uuid != null) {
            PatientRegistrationActivity.startNewPatientRegistration(this, uuid)
        } else {
            PatientRegistrationActivity.startPatientRegistration(this@PersonalConsentActivity)
        }
        setResult(AppConstants.PERSONAL_CONSENT_ACCEPT)
        this@PersonalConsentActivity.finish()
    }

    private companion object {
        const val KEY_CONSENT_PATIENT_UUID = "consentPatientUuid"
    }
}