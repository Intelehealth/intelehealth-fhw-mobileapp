package org.intelehealth.cms.evidence.internal

import org.intelehealth.cms.evidence.api.ClipQuality
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Synthetic audio: [speechSeconds] of a loud tone followed by [silentSeconds] of near silence. */
internal fun clip(
    speechSeconds: Double,
    silentSeconds: Double = 0.0,
): ShortArray {
    val speech = (speechSeconds * SAMPLE_RATE).toInt()
    val total = speech + (silentSeconds * SAMPLE_RATE).toInt()
    return ShortArray(total) { i ->
        if (i < speech) (8000 * sin(2 * PI * 220 * i / SAMPLE_RATE)).toInt().toShort() else (i % 3 - 1).toShort()
    }
}

class ClipQualityCheckTest {
    private fun check(samples: ShortArray) = ClipQualityCheck.analyze(samples, samples.size, SAMPLE_RATE, 15, 0.5)

    @Test
    fun acceptsFifteenSecondsOfSpeech() {
        val quality = check(clip(16.0))
        assertTrue(quality is ClipQuality.Acceptable)
        assertEquals(16_000L, quality.durationMillis)
    }

    @Test
    fun refusesAShortClip() {
        val quality = check(clip(14.9))
        assertTrue(quality is ClipQuality.TooShort)
        assertEquals(15_000L, (quality as ClipQuality.TooShort).minimumMillis)
    }

    @Test
    fun refusesAMostlySilentClip() {
        val quality = check(clip(5.0, silentSeconds = 15.0))
        assertTrue(quality is ClipQuality.MostlySilent)
        assertEquals(0.75, (quality as ClipQuality.MostlySilent).silenceRatio, 0.01)
    }

    @Test
    fun halfSilenceIsStillAcceptable() {
        assertTrue(check(clip(10.0, silentSeconds = 10.0)).isAcceptable)
    }

    @Test
    fun emptyAudioIsTooShort() {
        assertTrue(check(ShortArray(0)) is ClipQuality.TooShort)
    }
}

class WavTest {
    @Test
    fun writesAStandardHeaderAndLittleEndianSamples() {
        val wav = Wav.encode(shortArrayOf(1, -2), 2, SAMPLE_RATE)
        assertEquals(44 + 4, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        assertEquals(4, le32(wav, 40))
        assertEquals(SAMPLE_RATE, le32(wav, 24))
        assertArrayEquals(byteArrayOf(1, 0, 0xFE.toByte(), 0xFF.toByte()), wav.copyOfRange(44, 48))
    }

    private fun le32(
        bytes: ByteArray,
        at: Int,
    ): Int = (0 until 4).sumOf { (bytes[at + it].toInt() and 0xFF) shl (8 * it) }
}

class ObjectKeysTest {
    @Test
    fun fillsEveryPlaceholderWithUtcDate() {
        // 2026-12-10T23:30:00Z: still the 10th in UTC.
        val format = "{kind}-{date}-{patientUuid}-{evidenceId}"
        val key = ObjectKeys.build(format, "consent-audio", 1_796_945_400_000L, "p-1", "e-9")
        assertEquals("consent-audio-2026-12-10-p-1-e-9", key)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesAPatientUuidThatCouldChangeThePath() {
        ObjectKeys.build("{patientUuid}", "consent-audio", 0L, "../other", "e")
    }

    @Test
    fun hashesMatchKnownValues() {
        val hash = Sha256("abc".encodeToByteArray())
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash.hex)
        assertEquals("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=", hash.base64)
    }
}
