package org.intelehealth.cms.core.internal.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.ResolvedConfig
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import org.intelehealth.cms.jurisdiction.LanguageCode

/** Highest config schema major version this SDK understands. */
internal const val SUPPORTED_SCHEMA_VERSION = 1

private const val DEFAULT_MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024
private const val DEFAULT_MAX_QUEUE_AGE_DAYS = 30
private const val DEFAULT_LOCKOUT_SECONDS = 900

internal class Resolution(
    val config: ResolvedConfig,
    val warnings: List<String>,
)

/**
 * Merges the five layers into one [ResolvedConfig]. A later layer wins, but only for
 * keys it may set, and only within the pack's legal limits; refused values are
 * skipped with a warning, so a host app or a bad remote file cannot switch off a
 * legal requirement or break the SDK.
 */
internal class ConfigResolver(
    private val pack: JurisdictionPack,
) {
    fun sdkDefaults(): ConfigLayer =
        ConfigLayer(
            Layer.SDK_DEFAULT,
            mapOf(
                ConfigKeys.MAX_ATTACHMENT_BYTES to JsonPrimitive(DEFAULT_MAX_ATTACHMENT_BYTES),
                ConfigKeys.MAX_QUEUE_AGE_DAYS to JsonPrimitive(DEFAULT_MAX_QUEUE_AGE_DAYS),
                ConfigKeys.TREAT_CONFLICT_AS_SYNCED to JsonPrimitive(false),
                ConfigKeys.EVIDENCE_KEY_FORMAT to JsonPrimitive("{kind}-{date}-{patientUuid}-{evidenceId}"),
                ConfigKeys.LOCKOUT_FALLBACK_SECONDS to JsonPrimitive(DEFAULT_LOCKOUT_SECONDS),
            ),
        )

    fun packDefaults(): ConfigLayer =
        ConfigLayer(
            Layer.PACK,
            buildMap {
                put(
                    ConfigKeys.LANGUAGES_ALLOWED,
                    JsonArray(pack.language.supportedLanguages.map { JsonPrimitive(it.value) }),
                )
                put(ConfigKeys.LANGUAGES_DEFAULT, JsonPrimitive(pack.language.defaultLanguage.value))
                put(ConfigKeys.RECONSENT_ON_POLICY_CHANGE, JsonPrimitive(pack.consentCapture.reconsentOnPolicyChange))
                put(ConfigKeys.MIN_CLIP_SECONDS, JsonPrimitive(pack.evidence.minClipSeconds))
                put(ConfigKeys.MAX_SILENCE_RATIO, JsonPrimitive(pack.evidence.maxSilenceRatio))
                pack.retention.maxOutboxAgeDays?.let { put(ConfigKeys.MAX_QUEUE_AGE_DAYS, JsonPrimitive(it)) }
            },
        )

    /** [layers] are the bundled, remote and host layers; SDK and pack defaults are added here. */
    fun resolve(layers: List<ConfigLayer>): Resolution {
        val warnings = mutableListOf<String>()
        val merged = mutableMapOf<String, JsonElement>()
        (listOf(sdkDefaults(), packDefaults()) + layers.sortedBy { it.layer.ordinal }).forEach { layer ->
            apply(layer, merged, warnings)
        }
        return Resolution(build(merged, warnings), warnings)
    }

    private fun apply(
        layer: ConfigLayer,
        merged: MutableMap<String, JsonElement>,
        warnings: MutableList<String>,
    ) {
        val version = (layer.values[ConfigKeys.SCHEMA_VERSION] as? JsonPrimitive)?.content?.toIntOrNull()
        if (version != null && version > SUPPORTED_SCHEMA_VERSION) {
            warnings += "${layer.layer}: schemaVersion $version is newer than $SUPPORTED_SCHEMA_VERSION; layer ignored"
            return
        }
        layer.values.forEach { (key, value) ->
            if (key == ConfigKeys.SCHEMA_VERSION || key == ConfigKeys.CONFIG_VERSION) return@forEach
            val reason = refusal(layer.layer, key, value)
            if (reason == null) merged[key] = value else warnings += "${layer.layer}: $key $reason; ignored"
        }
    }

    private fun refusal(
        layer: Layer,
        key: String,
        value: JsonElement,
    ): String? {
        val spec = ConfigKeys.specFor(key) ?: return "is not a known key"
        return when {
            layer !in spec.writableBy -> "may not be set by this layer"
            !ConfigKeys.hasType(value, spec.type) -> "must be ${spec.type}"
            else -> spec.check(value, pack)
        }
    }

    private fun build(
        merged: Map<String, JsonElement>,
        warnings: MutableList<String>,
    ): ResolvedConfig {
        val allowed =
            merged
                .getValue(ConfigKeys.LANGUAGES_ALLOWED)
                .strings()
                .map(::LanguageCode)
                .toSet()
        var default = LanguageCode(merged.getValue(ConfigKeys.LANGUAGES_DEFAULT).text())
        if (default !in allowed) {
            warnings += "languages.default $default is not in languages.allowed; using ${allowed.first()}"
            default = allowed.first()
        }
        return ResolvedConfig(
            schemaVersion = SUPPORTED_SCHEMA_VERSION,
            enabledModules = merged[ConfigKeys.MODULES_ENABLED]?.strings()?.map(::ModuleId)?.toSet(),
            allowedLanguages = allowed,
            defaultLanguage = default,
            reconsentOnPolicyChange = merged.getValue(ConfigKeys.RECONSENT_ON_POLICY_CHANGE).bool(),
            maxAttachmentBytes = merged.getValue(ConfigKeys.MAX_ATTACHMENT_BYTES).long(),
            maxQueueAgeDays = merged.getValue(ConfigKeys.MAX_QUEUE_AGE_DAYS).int(),
            treatConflictAsSynced = merged.getValue(ConfigKeys.TREAT_CONFLICT_AS_SYNCED).bool(),
            minClipSeconds = merged.getValue(ConfigKeys.MIN_CLIP_SECONDS).int(),
            maxSilenceRatio = merged.getValue(ConfigKeys.MAX_SILENCE_RATIO).double(),
            evidenceKeyFormat = merged.getValue(ConfigKeys.EVIDENCE_KEY_FORMAT).text(),
            withdrawalContact = merged[ConfigKeys.WITHDRAWAL_CONTACT]?.text(),
            lockoutFallbackSeconds = merged.getValue(ConfigKeys.LOCKOUT_FALLBACK_SECONDS).int(),
            certificatePins =
                merged
                    .filterKeys { it.startsWith(ConfigKeys.PIN_PREFIX) }
                    .map { (key, value) -> key.removePrefix(ConfigKeys.PIN_PREFIX) to value.strings().toSet() }
                    .toMap(),
            texts =
                merged
                    .filterKeys { key -> ConfigKeys.TEXT_PREFIXES.any(key::startsWith) }
                    .mapValues { it.value.text() },
            ui =
                merged
                    .filterKeys { it.startsWith(ConfigKeys.UI_PREFIX) && !it.startsWith("ui.legalCopy.") }
                    .mapValues { it.value.text() },
        )
    }
}
