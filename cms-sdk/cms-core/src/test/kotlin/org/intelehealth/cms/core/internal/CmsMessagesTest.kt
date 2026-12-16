package org.intelehealth.cms.core.internal

import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsMessages
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsMessagesTest {
    private val config =
        ConfigResolver(DpdpIndia)
            .resolve(
                listOf(
                    ConfigLayer(
                        Layer.BUNDLED,
                        mapOf(
                            "error.network.hi" to JsonPrimitive("इंटरनेट नहीं है"),
                            "error.network.en" to JsonPrimitive("You're offline"),
                        ),
                    ),
                ),
            ).config
    private val messages = CmsMessages { config }

    @Test
    fun usesConfiguredTextInRequestedLanguageThenEnglishThenDefault() {
        assertEquals("इंटरनेट नहीं है", messages.forError(CmsError.Network(null), LanguageCode("hi")))
        assertEquals("You're offline", messages.forError(CmsError.Network(null), LanguageCode("ta")))
        assertTrue(messages.forError(CmsError.Forbidden, LanguageCode("hi")).isNotBlank())
    }
}
