package org.intelehealth.cms.core.internal.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.intelehealth.cms.core.SecureStore
import java.security.GeneralSecurityException

/**
 * [SecureStore] backed by an AES-256-GCM key that never leaves the Android Keystore.
 * Values are stored encrypted in private SharedPreferences. Replaces the deprecated
 * EncryptedSharedPreferences. If the key is lost (e.g. device restore), stored
 * values read as null and the user signs in again.
 */
internal class KeystoreSecureStore(
    context: Context,
) : SecureStore {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(ALIAS)

    @Synchronized
    override fun get(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            String(cipher.decrypt(Base64.decode(stored, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            prefs.edit().remove(key).apply()
            null
        } catch (_: IllegalArgumentException) {
            prefs.edit().remove(key).apply()
            null
        }
    }

    @Synchronized
    override fun put(
        key: String,
        value: String?,
    ) {
        if (value == null) {
            prefs.edit().remove(key).apply()
        } else {
            val sealed = cipher.encrypt(value.toByteArray(Charsets.UTF_8))
            prefs.edit().putString(key, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
        }
    }

    private companion object {
        const val PREFS = "org.intelehealth.cms.secure"
        const val ALIAS = "org.intelehealth.cms.master"
    }
}
