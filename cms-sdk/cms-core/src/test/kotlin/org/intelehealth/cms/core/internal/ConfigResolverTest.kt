package org.intelehealth.cms.core.internal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.core.internal.config.flatten
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigResolverTest {
    private companion object {
        const val PIN = "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    }

    private val resolver = ConfigResolver(DpdpIndia)

    private fun layer(
        layer: Layer,
        json: String,
    ) = ConfigLayer(layer, (Json.parseToJsonElement(json) as JsonObject).flatten())

    @Test
    fun defaultsComeFromSdkAndPack() {
        val config = resolver.resolve(emptyList()).config
        assertEquals(DpdpIndia.language.supportedLanguages, config.allowedLanguages)
        assertEquals(LanguageCode("en"), config.defaultLanguage)
        assertEquals(15, config.minClipSeconds)
        assertTrue(config.reconsentOnPolicyChange)
        assertFalse(config.treatConflictAsSynced)
        assertNull(config.enabledModules)
    }

    @Test
    fun laterLayersWinWithinLimits() {
        val bundled =
            layer(Layer.BUNDLED, """{"modules":{"enabled":["consent","evidence"]},"evidence":{"minClipSeconds":20}}""")
        val remote =
            layer(
                Layer.REMOTE,
                """{"evidence":{"minClipSeconds":25},"languages":{"allowed":["en","hi"],"default":"hi"}}""",
            )
        val config = resolver.resolve(listOf(remote, bundled)).config
        assertEquals(setOf(ModuleId.CONSENT, ModuleId.EVIDENCE), config.enabledModules)
        assertEquals(25, config.minClipSeconds)
        assertEquals(LanguageCode("hi"), config.defaultLanguage)
        assertEquals(setOf(LanguageCode("en"), LanguageCode("hi")), config.allowedLanguages)
    }

    @Test
    fun legalMinimumsCannotBeLoosened() {
        val bundled =
            layer(
                Layer.BUNDLED,
                """{"evidence":{"minClipSeconds":5,"maxSilenceRatio":0.9},"consent":{"reconsentOnPolicyChange":false},
                   "languages":{"allowed":["en","fr"]}}""",
            )
        val resolution = resolver.resolve(listOf(bundled))
        assertEquals(15, resolution.config.minClipSeconds)
        assertEquals(0.5, resolution.config.maxSilenceRatio, 0.0)
        assertTrue(resolution.config.reconsentOnPolicyChange)
        assertFalse(LanguageCode("fr") in resolution.config.allowedLanguages)
        assertEquals(4, resolution.warnings.size)
    }

    @Test
    fun remoteConfigCannotRaiseTheAttachmentLimitPastTheCeiling() {
        val remote = layer(Layer.REMOTE, """{"grievance":{"maxAttachmentBytes":52428800}}""")
        val resolution = resolver.resolve(listOf(remote))
        assertEquals(5L * 1024 * 1024, resolution.config.maxAttachmentBytes)
        assertEquals(1, resolution.warnings.size)
    }

    @Test
    fun hostMaySetOnlyUiKeys() {
        val host =
            ConfigLayer(
                Layer.HOST,
                mapOf("ui.primaryColor" to JsonPrimitive("#00695C"), "evidence.minClipSeconds" to JsonPrimitive(30)),
            )
        val resolution = resolver.resolve(listOf(host))
        assertEquals("#00695C", resolution.config.ui["ui.primaryColor"])
        assertEquals(15, resolution.config.minClipSeconds)
        assertTrue(resolution.warnings.single().contains("may not be set"))
    }

    @Test
    fun wrongTypesUnknownKeysAndNewerSchemasAreIgnored() {
        val bundled = layer(Layer.BUNDLED, """{"evidence":{"minClipSeconds":"20"},"surprise":true}""")
        val future = layer(Layer.REMOTE, """{"schemaVersion":2,"evidence":{"minClipSeconds":40}}""")
        val resolution = resolver.resolve(listOf(bundled, future))
        assertEquals(15, resolution.config.minClipSeconds)
        assertEquals(3, resolution.warnings.size)
    }

    @Test
    fun textsAndPinsAreCollected() {
        val remote =
            layer(
                Layer.REMOTE,
                """{"consent":{"notice":{"hi":"सूचना"}},"error":{"network":{"en":"Offline"}},
                   "security":{"certificatePins":{"cms.example.org":["$PIN"]}}}""",
            )
        val config = resolver.resolve(listOf(remote)).config
        assertEquals("सूचना", config.text("consent.notice", LanguageCode("hi")))
        assertEquals("Offline", config.texts["error.network.en"])
        assertEquals(1, config.certificatePins["cms.example.org"]?.size)
    }

    @Test
    fun pinsForAnInvalidHostAreDroppedSoNetworkingStillWorks() {
        val remote =
            layer(
                Layer.REMOTE,
                """{"security":{"certificatePins":{"bad host":["$PIN"],"*.example.org":["$PIN"]}}}""",
            )
        val resolution = resolver.resolve(listOf(remote))
        assertEquals(setOf("*.example.org"), resolution.config.certificatePins.keys)
        assertEquals(1, resolution.warnings.size)
    }
}
