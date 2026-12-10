package org.intelehealth.cms.jurisdiction

import java.util.Locale

/** Which languages a notice can be shown in, and how a device locale maps to an API code. */
public interface LanguagePolicy {
    /** Every language the notice and consent form may be shown in. */
    public val supportedLanguages: Set<LanguageCode>

    /** Language used when the person has not chosen one. Must be in [supportedLanguages]. */
    public val defaultLanguage: LanguageCode

    /**
     * Maps a device or user locale to the code the API accepts, or null when the
     * language is not supported. Region and script are dropped (en-IN -> en).
     */
    public fun toApiCode(locale: Locale): LanguageCode?
}

/** A language code as the API accepts it in `language_selected`, e.g. "en", "hi". */
@JvmInline
public value class LanguageCode(
    public val value: String,
) {
    override fun toString(): String = value
}
