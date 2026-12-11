package org.intelehealth.cms.core

import org.intelehealth.cms.jurisdiction.LanguageCode

/**
 * The one immutable configuration the SDK runs with, merged from five layers:
 * SDK defaults, jurisdiction pack (locked legal minimums), bundled file, signed
 * remote config, host overrides (UI only). Observe [IntelehealthCms.config].
 */
public class ResolvedConfig
    @Suppress("LongParameterList")
    internal constructor(
        public val schemaVersion: Int,
        /** Modules switched on, or null when every installed module is on. */
        public val enabledModules: Set<ModuleId>?,
        public val allowedLanguages: Set<LanguageCode>,
        public val defaultLanguage: LanguageCode,
        public val reconsentOnPolicyChange: Boolean,
        public val maxAttachmentBytes: Long,
        public val maxQueueAgeDays: Int,
        /** Treat a 409 on a queued write as already synced. Off until the CMS confirms idempotency. */
        public val treatConflictAsSynced: Boolean,
        public val minClipSeconds: Int,
        public val maxSilenceRatio: Double,
        /** S3 object key pattern; placeholders {kind}, {date} (UTC yyyy-MM-dd), {patientUuid}, {evidenceId}. */
        public val evidenceKeyFormat: String,
        public val withdrawalContact: String?,
        public val lockoutFallbackSeconds: Int,
        /** Extra certificate pins by host (`sha256/...`), added to the pins given at init. */
        public val certificatePins: Map<String, Set<String>>,
        /** Notice, consent form, script, legal copy and error texts by dotted key ending in a language. */
        public val texts: Map<String, String>,
        /** Host UI settings (`ui.*`). */
        public val ui: Map<String, String>,
    ) {
        /** Text for [key] in [language], e.g. text("consent.notice", hi). */
        public fun text(
            key: String,
            language: LanguageCode,
        ): String? = texts["$key.${language.value}"]
    }

/** Remote config endpoint. The response must be signed with the key matching [publicKeyBase64]. */
public class RemoteConfig(
    public val url: String,
    /** X.509 (SubjectPublicKeyInfo) EC P-256 public key, Base64. Signature: SHA256withECDSA. */
    public val publicKeyBase64: String,
    public val ttlMillis: Long,
)
