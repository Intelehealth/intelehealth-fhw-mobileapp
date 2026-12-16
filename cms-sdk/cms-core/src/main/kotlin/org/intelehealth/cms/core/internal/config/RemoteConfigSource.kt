package org.intelehealth.cms.core.internal.config

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import okio.ByteString.Companion.decodeBase64
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.RemoteConfig
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

private val SUCCESS = 200..299

/**
 * Signed remote config: { "config": "<JSON text>", "signature": "<Base64>" }.
 * The signature (SHA256withECDSA) covers the exact bytes of "config", so no JSON
 * canonicalisation is needed. The last good copy is kept on disk and used until a
 * newer one verifies. Open question B6: who hosts and signs it.
 *
 * Replay: the signed config carries "configVersion" (a whole number). A fetched config whose
 * version is below the one already accepted is refused, so an older, validly signed copy served
 * again (e.g. by a proxy) cannot roll back pins or limits. A config without it counts as 0.
 */
internal class RemoteConfigSource(
    private val remote: RemoteConfig,
    private val engine: () -> HttpEngine,
    private val cacheFile: File,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Last verified config, from memory or disk. */
    @Volatile
    var current: ConfigLayer? = readCache()?.let(::toLayer)
        private set

    private var fetchedAt: Long = if (cacheFile.exists()) cacheFile.lastModified() else 0L

    fun isStale(): Boolean = clock.nowMillis() - fetchedAt >= remote.ttlMillis

    /** Fetches and verifies; returns true when a new config was accepted. */
    suspend fun refresh(): Boolean {
        val body = fetch() ?: return false
        val layer = verifiedLayer(body)?.takeIf { version(it) >= (current?.let(::version) ?: 0L) } ?: return false
        writeCache(body)
        fetchedAt = clock.nowMillis()
        current = layer
        return true
    }

    private suspend fun fetch(): String? =
        try {
            engine().get(remote.url, mapOf("Accept" to "application/json")).takeIf { it.status in SUCCESS }?.body
        } catch (_: IOException) {
            null
        }

    private fun verifiedLayer(body: String): ConfigLayer? =
        parseEnvelope(body)
            ?.takeIf { verify(it.config, it.signature, remote.publicKeyBase64) }
            ?.let { toLayer(it.config) }

    private fun readCache(): String? =
        try {
            cacheFile
                .takeIf(File::exists)
                ?.readText()
                ?.let(::parseEnvelope)
                ?.takeIf {
                    verify(it.config, it.signature, remote.publicKeyBase64)
                }?.config
        } catch (_: IOException) {
            null
        }

    private fun writeCache(body: String) {
        try {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(body)
        } catch (_: IOException) {
            // Keep working from memory; the next refresh tries again.
        }
    }

    private fun parseEnvelope(body: String): Envelope? =
        try {
            json.decodeFromString(Envelope.serializer(), body)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun toLayer(config: String): ConfigLayer? =
        try {
            ConfigLayer(Layer.REMOTE, (json.parseToJsonElement(config) as JsonObject).flatten())
        } catch (_: SerializationException) {
            null
        } catch (_: ClassCastException) {
            null
        }

    private fun version(layer: ConfigLayer): Long =
        (layer.values[ConfigKeys.CONFIG_VERSION] as? JsonPrimitive)?.longOrNull ?: 0L

    @Serializable
    private class Envelope(
        val config: String,
        val signature: String,
    )

    companion object {
        fun verify(
            content: String,
            signatureBase64: String,
            publicKeyBase64: String,
        ): Boolean =
            try {
                val keyBytes = publicKeyBase64.decodeBase64()?.toByteArray() ?: return false
                val signatureBytes = signatureBase64.decodeBase64()?.toByteArray() ?: return false
                val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(key)
                    update(content.toByteArray(Charsets.UTF_8))
                    verify(signatureBytes)
                }
            } catch (_: GeneralSecurityException) {
                false
            }
    }
}
