package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.LanguagePolicy
import java.util.Locale

/**
 * English plus the 22 languages of the Eighth Schedule to the Constitution.
 * Codes are ISO 639-1 where one exists, otherwise ISO 639-2/3.
 * Open question B11: confirm the exact codes the CMS accepts.
 */
internal object DpdpLanguagePolicy : LanguagePolicy {
    val ENGLISH = LanguageCode("en")

    val EIGHTH_SCHEDULE: Set<LanguageCode> =
        listOf(
            "as", // Assamese
            "bn", // Bengali
            "brx", // Bodo
            "doi", // Dogri
            "gu", // Gujarati
            "hi", // Hindi
            "kn", // Kannada
            "ks", // Kashmiri
            "kok", // Konkani
            "mai", // Maithili
            "ml", // Malayalam
            "mni", // Manipuri (Meitei)
            "mr", // Marathi
            "ne", // Nepali
            "or", // Odia
            "pa", // Punjabi
            "sa", // Sanskrit
            "sat", // Santali
            "sd", // Sindhi
            "ta", // Tamil
            "te", // Telugu
            "ur", // Urdu
        ).map(::LanguageCode).toSet()

    /** Codes some devices report for the same languages. */
    private val ALIASES: Map<String, String> =
        mapOf(
            "gom" to "kok", // Goan Konkani
            "ori" to "or",
        )

    override val supportedLanguages: Set<LanguageCode> = EIGHTH_SCHEDULE + ENGLISH

    override val defaultLanguage: LanguageCode = ENGLISH

    override fun toApiCode(locale: Locale): LanguageCode? {
        val language = locale.language.lowercase(Locale.ROOT)
        val code = LanguageCode(ALIASES[language] ?: language)
        return code.takeIf { it in supportedLanguages }
    }
}
