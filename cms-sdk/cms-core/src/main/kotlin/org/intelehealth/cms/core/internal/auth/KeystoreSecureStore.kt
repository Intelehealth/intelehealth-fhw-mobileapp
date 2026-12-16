package org.intelehealth.cms.core.internal.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.intelehealth.cms.core.SecureStore
import java.security.GeneralSecurityException
import java.security.ProviderException

/**
 * [SecureStore] backed by an AES-256-GCM key that never leaves the Android Keystore.
 * Values are stored encrypted in private SharedPreferences. Replaces the deprecated
 * EncryptedSharedPreferences. A value that cannot be decrypted reads as null but is kept,
 * so a passing Keystore error does not destroy it; callers decide (see CmsDatabase.open).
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
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: ProviderException) {
            // Some Keystore implementations throw this instead of a GeneralSecurityException; it
            // runs in Application.onCreate, so it must not crash every launch.
            null
        }
    }

    @Synchronized
    override fun contains(key: String): Boolean = prefs.contains(key)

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
