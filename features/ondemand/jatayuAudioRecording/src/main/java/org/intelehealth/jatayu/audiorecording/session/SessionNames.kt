package org.intelehealth.jatayu.audiorecording.session

import org.intelehealth.jatayu.audiorecording.debug.JatayuLog
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * VoiceDoc session names that don't reveal the visit to Jatayu.
 *
 * Name = "<HMAC-SHA256(key, visitUuid), first 24 hex chars>_<6 random chars>", e.g.
 * "9f3c2a7d41be08c5e6a1f02d_k7q2xm". The key is created on first use inside the Android Keystore
 * and can't be read out, so only this phone can work out which visit a name belongs to; Jatayu
 * (or anyone with a list of visit UUIDs) can't. The random part keeps every recording's name
 * unique when a visit is recorded more than once.
 *
 * Finding the visit for a returned name: [resolve] uses the name -> visit list saved by [remember];
 * if that's gone it hashes the candidate visits and compares; names in the old
 * "<visitUuid>_<startMillis>" format are still read directly.
 */
internal object SessionNames {

    private const val KEY_ALIAS = "jatayu_session_name_hmac"
    private const val KEYSTORE = "AndroidKeyStore"
    /** 24 hex chars = 96 bits: a clash between two visits is practically impossible. */
    private const val HASH_CHARS = 24
    private const val SUFFIX_CHARS = 6
    private const val SEPARATOR = '_'
    private const val SUFFIX_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
    /** Session name -> visit UUID, kept until the result arrives. */
    private const val MAP_PREFS = "voicedoc_session_visits"
    /** Names created before hashing: "<visitUuid>_<startMillis>". */
    private val LEGACY_NAME = Regex("^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}_\\d+$")

    private val random = SecureRandom()

    /** A new session name for [visitUuid]. */
    fun newName(visitUuid: String): String {
        val hash = runCatching { hash(visitUuid) }.getOrElse {
            // Keystore broken on this device: a random name still hides the visit; it is found
            // again through the saved name -> visit list only.
            JatayuLog.e(it) { "VoiceDoc: session name hash failed, using a random name" }
            randomChars(HASH_CHARS, "0123456789abcdef")
        }
        return "$hash$SEPARATOR${randomChars(SUFFIX_CHARS, SUFFIX_ALPHABET)}"
    }

    /** Remembers which visit [name] belongs to, until [forget]. */
    fun remember(context: Context, name: String, visitUuid: String) {
        prefs(context).edit().putString(name, visitUuid).apply()
    }

    fun forget(context: Context, name: String?) {
        if (name != null) prefs(context).edit().remove(name).apply()
    }

    /**
     * The visit UUID [name] was created for, or null if it can't be worked out.
     *
     * @param candidates visit UUIDs it may belong to (e.g. visits waiting for a result), checked
     *   by hashing when the saved list doesn't have the name
     */
    fun resolve(context: Context, name: String?, candidates: Collection<String>): String? {
        if (name.isNullOrBlank()) return null
        prefs(context).getString(name, null)?.let { return it }
        if (LEGACY_NAME.matches(name)) return name.substringBefore(SEPARATOR)
        val hash = name.substringBefore(SEPARATOR)
        return candidates.firstOrNull { candidate ->
            runCatching { hash(candidate) }.getOrNull() == hash
        }
    }

    private fun hash(visitUuid: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key())
        val bytes = mac.doFinal(visitUuid.trim().lowercase().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(HASH_CHARS)
    }

    @Synchronized
    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return generator.generateKey()
    }

    private fun randomChars(count: Int, alphabet: String): String =
        String(CharArray(count) { alphabet[random.nextInt(alphabet.length)] })

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(MAP_PREFS, Context.MODE_PRIVATE)
}
