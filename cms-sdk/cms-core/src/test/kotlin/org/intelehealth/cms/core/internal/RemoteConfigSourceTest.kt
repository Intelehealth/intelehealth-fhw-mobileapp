package org.intelehealth.cms.core.internal

import kotlinx.coroutines.test.runTest
import org.intelehealth.cms.core.RemoteConfig
import org.intelehealth.cms.core.internal.config.RemoteConfigSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class RemoteConfigSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val publicKey = Base64.getEncoder().encodeToString(keys.public.encoded)
    private val clock = FakeClock()
    private val http = FakeHttpEngine()

    private fun sign(content: String): String =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(keys.private)
            update(content.toByteArray())
            Base64.getEncoder().encodeToString(sign())
        }

    private fun envelope(
        config: String,
        signature: String = sign(config),
    ): String {
        val quoted = config.replace("\\", "\\\\").replace("\"", "\\\"")
        return """{"config":"$quoted","signature":"$signature"}"""
    }

    private fun source(file: File = File(folder.root, "remote.json")) =
        RemoteConfigSource(
            RemoteConfig("https://cfg.test/c.json", publicKey, ttlMillis = 60_000),
            { http },
            file,
            clock,
        )

    @Test
    fun anOlderSignedConfigCannotBeReplayed() =
        runTest {
            val source = source()
            http.reply(200, envelope("""{"configVersion":5,"evidence":{"minClipSeconds":20}}"""))
            assertTrue(source.refresh())

            http.reply(200, envelope("""{"configVersion":4,"evidence":{"minClipSeconds":5}}"""))
            assertFalse(source.refresh())
            http.reply(200, envelope("""{"evidence":{"minClipSeconds":5}}"""))
            assertFalse(source.refresh())
            assertEquals("20", source.current!!.values["evidence.minClipSeconds"].toString())

            http.reply(200, envelope("""{"configVersion":6,"evidence":{"minClipSeconds":25}}"""))
            assertTrue(source.refresh())
        }

    @Test
    fun acceptsSignedConfigAndCachesIt() =
        runTest {
            val config = """{"evidence":{"minClipSeconds":20}}"""
            http.reply(200, envelope(config))
            val first = source()
            assertTrue(first.refresh())
            assertEquals("20", first.current!!.values["evidence.minClipSeconds"].toString())

            // A new instance reads the verified copy from disk without a network call.
            assertEquals("20", source().current!!.values["evidence.minClipSeconds"].toString())
        }

    @Test
    fun rejectsTamperedConfig() =
        runTest {
            val signature = sign("""{"evidence":{"minClipSeconds":20}}""")
            http.reply(200, envelope("""{"evidence":{"minClipSeconds":99}}""", signature))
            val source = source()
            assertFalse(source.refresh())
            assertNull(source.current)
        }

    @Test
    fun rejectsTamperedCacheFile() {
        val file = File(folder.root, "remote.json")
        file.writeText(envelope("""{"a":1}""", sign("""{"a":2}""")))
        assertNull(source(file).current)
    }

    @Test
    fun staleAfterTtl() =
        runTest {
            http.reply(200, envelope("{}"))
            val source = source()
            assertTrue(source.isStale())
            source.refresh()
            assertFalse(source.isStale())
            clock.now += 60_000
            assertTrue(source.isStale())
        }
}
