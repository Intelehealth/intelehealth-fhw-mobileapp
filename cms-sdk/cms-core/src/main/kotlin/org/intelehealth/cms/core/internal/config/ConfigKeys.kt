package org.intelehealth.cms.core.internal.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import org.intelehealth.cms.jurisdiction.LanguageCode

/** Highest grievance.maxAttachmentBytes any config may set: 10 MB. */
internal const val MAX_ATTACHMENT_CEILING = 10L * 1024 * 1024

internal enum class ValueType { BOOL, INT, LONG, DOUBLE, STRING, STRING_LIST }

/**
 * A known config key: its type, which layers may set it, and a check against the
 * jurisdiction pack. A check returns a reason when the value is refused, e.g. when a
 * fiduciary tries to loosen a legal minimum.
 */
internal class KeySpec(
    val type: ValueType,
    val writableBy: Set<Layer>,
    val check: (value: JsonElement, pack: JurisdictionPack) -> String? = { _, _ -> null },
)

internal object ConfigKeys {
    const val SCHEMA_VERSION = "schemaVersion"

    /** Signed remote config only: a number that must not go down, so an old signed copy cannot be replayed. */
    const val CONFIG_VERSION = "configVersion"
    const val MODULES_ENABLED = "modules.enabled"
    const val LANGUAGES_ALLOWED = "languages.allowed"
    const val LANGUAGES_DEFAULT = "languages.default"
    const val RECONSENT_ON_POLICY_CHANGE = "consent.reconsentOnPolicyChange"
    const val MAX_ATTACHMENT_BYTES = "grievance.maxAttachmentBytes"
    const val MAX_QUEUE_AGE_DAYS = "sync.maxQueueAgeDays"
    const val TREAT_CONFLICT_AS_SYNCED = "sync.treatConflictAsSynced"
    const val MIN_CLIP_SECONDS = "evidence.minClipSeconds"
    const val MAX_SILENCE_RATIO = "evidence.maxSilenceRatio"
    const val EVIDENCE_KEY_FORMAT = "evidence.s3KeyFormat"
    const val WITHDRAWAL_CONTACT = "consent.withdrawalContact"
    const val LOCKOUT_FALLBACK_SECONDS = "auth.lockoutFallbackSeconds"
    const val PIN_PREFIX = "security.certificatePins."
    const val UI_PREFIX = "ui."

    /** Text keys: the last segment is the language, e.g. consent.notice.hi. */
    val TEXT_PREFIXES = listOf("consent.notice.", "consent.form.", "consent.script.", "error.", "ui.legalCopy.")

    private val CONFIG_LAYERS = setOf(Layer.BUNDLED, Layer.REMOTE)
    private val DEFAULT_AND_CONFIG = setOf(Layer.SDK_DEFAULT, Layer.BUNDLED, Layer.REMOTE)
    private val PACK_AND_CONFIG = setOf(Layer.PACK, Layer.BUNDLED, Layer.REMOTE)
    private val UI_LAYERS = setOf(Layer.BUNDLED, Layer.REMOTE, Layer.HOST)
    private val PIN = Regex("^sha256/[A-Za-z0-9+/]{43}=$")

    /** A host name as OkHttp's CertificatePinner takes it, optionally with a * or ** wildcard label. */
    private val HOST =
        Regex("^(\\*\\*?\\.)?([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$", RegexOption.IGNORE_CASE)

    private val exact: Map<String, KeySpec> =
        mapOf(
            MODULES_ENABLED to KeySpec(ValueType.STRING_LIST, DEFAULT_AND_CONFIG),
            LANGUAGES_ALLOWED to
                KeySpec(ValueType.STRING_LIST, PACK_AND_CONFIG) { value, pack ->
                    val codes = value.strings()
                    when {
                        codes.isEmpty() -> "must list at least one language"
                        codes.any { LanguageCode(it) !in pack.language.supportedLanguages } ->
                            "contains a language the ${pack.id} pack does not support"
                        else -> null
                    }
                },
            LANGUAGES_DEFAULT to
                KeySpec(ValueType.STRING, PACK_AND_CONFIG) { value, pack ->
                    "not supported by the ${pack.id} pack".takeIf {
                        LanguageCode(value.text()) !in pack.language.supportedLanguages
                    }
                },
            RECONSENT_ON_POLICY_CHANGE to
                KeySpec(ValueType.BOOL, PACK_AND_CONFIG) { value, pack ->
                    "locked on by the ${pack.id} pack".takeIf {
                        pack.consentCapture.reconsentOnPolicyChange && !value.bool()
                    }
                },
            // Attachments are held whole in memory and base64-encoded; remote config cannot raise
            // the limit past what a low-end phone can hold.
            MAX_ATTACHMENT_BYTES to
                KeySpec(ValueType.LONG, DEFAULT_AND_CONFIG) { value, pack ->
                    positive(value, pack) ?: "above the SDK ceiling of $MAX_ATTACHMENT_CEILING bytes".takeIf {
                        value.long() > MAX_ATTACHMENT_CEILING
                    }
                },
            MAX_QUEUE_AGE_DAYS to
                KeySpec(ValueType.INT, DEFAULT_AND_CONFIG + Layer.PACK) { value, pack ->
                    val ceiling = pack.retention.maxOutboxAgeDays
                    positive(value, pack) ?: "above the ${pack.id} pack's $ceiling days".takeIf {
                        ceiling != null && value.int() > ceiling
                    }
                },
            TREAT_CONFLICT_AS_SYNCED to KeySpec(ValueType.BOOL, DEFAULT_AND_CONFIG),
            MIN_CLIP_SECONDS to
                KeySpec(ValueType.INT, PACK_AND_CONFIG) { value, pack ->
                    "below the ${pack.id} pack's ${pack.evidence.minClipSeconds} s".takeIf {
                        value.int() < pack.evidence.minClipSeconds
                    }
                },
            MAX_SILENCE_RATIO to
                KeySpec(ValueType.DOUBLE, PACK_AND_CONFIG) { value, pack ->
                    val ratio = value.double()
                    "must be above 0 and at most the ${pack.id} pack's ${pack.evidence.maxSilenceRatio}".takeIf {
                        ratio <= 0.0 || ratio > pack.evidence.maxSilenceRatio
                    }
                },
            EVIDENCE_KEY_FORMAT to KeySpec(ValueType.STRING, DEFAULT_AND_CONFIG),
            WITHDRAWAL_CONTACT to KeySpec(ValueType.STRING, CONFIG_LAYERS),
            LOCKOUT_FALLBACK_SECONDS to KeySpec(ValueType.INT, DEFAULT_AND_CONFIG, ::positive),
        )

    /** Pins for one host; a bad host name would make OkHttp refuse every connection. */
    private fun pinSpec(host: String) =
        KeySpec(ValueType.STRING_LIST, CONFIG_LAYERS) { value, _ ->
            pinProblem(host, value.strings())
        }

    /** Why these pins for [host] cannot be used, or null; for config and for the builder's own pins. */
    fun pinProblem(
        host: String,
        pins: Collection<String>,
    ): String? =
        when {
            !HOST.matches(host) -> "\"$host\" is not a host name (e.g. api.example.org or *.example.org)"
            pins.any { !PIN.matches(it) } -> "pins must look like sha256/<base64>"
            else -> null
        }

    private val textSpec = KeySpec(ValueType.STRING, CONFIG_LAYERS)
    private val uiSpec = KeySpec(ValueType.STRING, UI_LAYERS)

    fun specFor(key: String): KeySpec? =
        exact[key]
            ?: when {
                key.startsWith(PIN_PREFIX) -> pinSpec(key.removePrefix(PIN_PREFIX))
                TEXT_PREFIXES.any(key::startsWith) -> textSpec
                key.startsWith(UI_PREFIX) -> uiSpec
                else -> null
            }

    fun hasType(
        value: JsonElement,
        type: ValueType,
    ): Boolean =
        when (type) {
            ValueType.BOOL -> (value as? JsonPrimitive)?.booleanOrNull != null
            ValueType.INT -> (value as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull != null
            ValueType.LONG -> (value as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull != null
            ValueType.DOUBLE -> (value as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull != null
            ValueType.STRING -> (value as? JsonPrimitive)?.isString == true
            ValueType.STRING_LIST -> value is JsonArray && value.all { (it as? JsonPrimitive)?.isString == true }
        }

    @Suppress("UnusedParameter")
    private fun positive(
        value: JsonElement,
        pack: JurisdictionPack,
    ): String? = "must be positive".takeIf { (value as JsonPrimitive).double() <= 0.0 }
}

internal fun JsonElement.text(): String = (this as JsonPrimitive).content

internal fun JsonElement.bool(): Boolean = (this as JsonPrimitive).booleanOrNull ?: false

internal fun JsonElement.int(): Int = (this as JsonPrimitive).intOrNull ?: 0

internal fun JsonElement.long(): Long = (this as JsonPrimitive).longOrNull ?: 0L

internal fun JsonElement.double(): Double = (this as JsonPrimitive).doubleOrNull ?: 0.0

internal fun JsonElement.strings(): List<String> = (this as? JsonArray)?.map { (it as JsonPrimitive).content }.orEmpty()
