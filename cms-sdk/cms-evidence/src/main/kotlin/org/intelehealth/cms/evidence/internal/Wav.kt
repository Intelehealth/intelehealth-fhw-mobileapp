package org.intelehealth.cms.evidence.internal

import java.io.ByteArrayOutputStream

private const val HEADER_BYTES = 44
private const val BITS_PER_SAMPLE = 16
private const val BYTES_PER_SAMPLE = 2
private const val PCM_FORMAT = 1
private const val FMT_CHUNK_SIZE = 16
private const val BYTE_MASK = 0xFF
private const val BITS_PER_BYTE = 8

/** 16-bit mono PCM WAV, little-endian, as played by MediaPlayer and any desktop player. */
internal object Wav {
    const val MIME_TYPE: String = "audio/wav"

    fun encode(
        samples: ShortArray,
        count: Int,
        sampleRate: Int,
    ): ByteArray {
        val dataBytes = count * BYTES_PER_SAMPLE
        val out = ByteArrayOutputStream(HEADER_BYTES + dataBytes)
        out.ascii("RIFF")
        out.int32(HEADER_BYTES - BITS_PER_BYTE + dataBytes)
        out.ascii("WAVE")
        out.ascii("fmt ")
        out.int32(FMT_CHUNK_SIZE)
        out.int16(PCM_FORMAT)
        out.int16(1)
        out.int32(sampleRate)
        out.int32(sampleRate * BYTES_PER_SAMPLE)
        out.int16(BYTES_PER_SAMPLE)
        out.int16(BITS_PER_SAMPLE)
        out.ascii("data")
        out.int32(dataBytes)
        for (i in 0 until count) out.int16(samples[i].toInt())
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.ascii(text: String) = write(text.toByteArray(Charsets.US_ASCII))

    private fun ByteArrayOutputStream.int16(value: Int) {
        write(value and BYTE_MASK)
        write((value shr BITS_PER_BYTE) and BYTE_MASK)
    }

    private fun ByteArrayOutputStream.int32(value: Int) {
        int16(value)
        int16(value shr (2 * BITS_PER_BYTE))
    }
}
