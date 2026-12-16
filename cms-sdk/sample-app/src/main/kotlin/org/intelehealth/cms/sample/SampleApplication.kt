package org.intelehealth.cms.sample

import android.app.Application
import android.content.Context
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.Environment
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.core.SessionProvider
import org.intelehealth.cms.jurisdiction.india.DpdpIndia

/**
 * Starts the SDK in the mode picked on the main screen. The SDK is initialised once per
 * process, so switching mode restarts the app.
 *
 * The URLs are placeholders: put a staging CMS (principal mode) or a fiduciary gateway
 * (gateway mode) here to try real calls.
 */
class SampleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val mode = SampleMode.read(this)
        IntelehealthCms.initialize(this) {
            environment = Environment.Staging(CMS_URL, REGION)
            fiduciaryId = FIDUCIARY_ID
            jurisdiction = DpdpIndia
            auth =
                when (mode) {
                    SampleMode.PRINCIPAL -> AuthMode.Principal
                    SampleMode.GATEWAY -> AuthMode.Gateway(GATEWAY_URL, SessionProvider { emptyMap() })
                }
            config { bundledJson = BUNDLED_CONFIG }
        }
    }

    private companion object {
        const val CMS_URL = "https://cms-staging.example.invalid"
        const val GATEWAY_URL = "https://gateway-staging.example.invalid/cms"
        const val FIDUCIARY_ID = "sample-fiduciary"
        const val REGION = "IN"

        /** English notice and route scripts so the consent screens can be walked through. */
        val BUNDLED_CONFIG =
            """
            {"languages": {"allowed": ["en"], "default": "en"},
             "consent": {
               "notice": {"en": "Sample notice: we use your health data to treat you."},
               "script": {
                 "ADULT": {"en": "Please say: I agree to share my health data for my treatment."},
                 "MINOR": {"en": "Parent, please say: I agree on behalf of my child."},
                 "SUPPORTED_ADULT": {"en": "Please say: I agree, with my supporter present."},
                 "LAWFUL_GUARDIAN": {"en": "Guardian, please say: I agree as lawful guardian."}
               }
             }}
            """.trimIndent()
    }
}

/** Which way the sample reaches the CMS; kept in preferences across restarts. */
enum class SampleMode {
    PRINCIPAL,
    GATEWAY,
    ;

    companion object {
        private const val PREFS = "cms_sample"
        private const val KEY = "mode"

        fun read(context: Context): SampleMode =
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null)
                ?.let { runCatching { valueOf(it) }.getOrNull() } ?: PRINCIPAL

        fun write(
            context: Context,
            mode: SampleMode,
        ) {
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, mode.name)
                .commit()
        }
    }
}
