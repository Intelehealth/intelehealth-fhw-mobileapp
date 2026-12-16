package org.intelehealth.consent.api

import android.util.Log

/**
 * Locates the consent plugin at runtime. The implementation module is optional:
 * when it is not bundled in the current flavor, [plugin] is null and the app keeps
 * its old consent screen.
 */
object ConsentPlugins {
    private const val TAG = "ConsentPlugins"
    private const val IMPLEMENTATION = "org.intelehealth.consent.ConsentPluginImpl"

    @JvmStatic
    val plugin: ConsentPlugin? by lazy {
        try {
            Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance() as ConsentPlugin
        } catch (e: ClassNotFoundException) {
            Log.i(TAG, "Consent module not bundled in this build")
            null
        } catch (e: Exception) {
            Log.e(TAG, "Unable to load consent plugin", e)
            null
        }
    }

    @JvmStatic
    val isBundled: Boolean get() = plugin != null
}
