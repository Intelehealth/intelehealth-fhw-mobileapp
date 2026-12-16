package org.intelehealth.cms.core

import org.intelehealth.cms.jurisdiction.LanguageCode

/**
 * User-facing text for errors. Looks up `error.<key>.<language>` in the config texts,
 * then `error.<key>.en`, then the SDK's English default. The server's message never
 * reaches users.
 */
public class CmsMessages internal constructor(
    private val config: () -> ResolvedConfig,
) {
    public fun forError(
        error: CmsError,
        language: LanguageCode? = null,
    ): String {
        val resolved = config()
        val lang = language ?: resolved.defaultLanguage
        return resolved.texts["error.${error.key}.${lang.value}"]
            ?: resolved.texts["error.${error.key}.$FALLBACK_LANGUAGE"]
            ?: DEFAULTS[error.key]
            ?: DEFAULTS.getValue("other")
    }

    private companion object {
        const val FALLBACK_LANGUAGE = "en"

        val DEFAULTS: Map<String, String> =
            mapOf(
                "validation" to "Some details are not valid. Please check and try again.",
                "unauthenticated" to "Your session has expired. Please sign in again.",
                "forbidden" to "You are not allowed to do this.",
                "not_found" to "We could not find this record.",
                "conflict" to "This has already been recorded.",
                "attachment_gone" to "This attachment is no longer available.",
                "attachment_too_large" to "This file is too large.",
                "locked_out" to "Too many attempts. Please wait and try again later.",
                "server" to "Something went wrong on our side. Please try again after some time.",
                "network" to "No internet connection. Your request is saved and will be sent later.",
                "module_unavailable" to "This feature is not available.",
                "policy_violation" to "This cannot be saved because a required step is missing.",
                "other" to "Something went wrong. Please try again after some time.",
            )
    }
}
