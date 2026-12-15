package org.intelehealth.cms.evidence.internal

import java.io.ByteArrayOutputStream

/**
 * Removes metadata from a JPEG without decoding it: every APP1 to APP15 segment (EXIF with GPS,
 * XMP, IPTC and the like) and every comment. APP0 (JFIF), the tables and the image data stay as
 * they are. A file it cannot walk up to the image data is refused rather than kept with its
 * metadata.
 */
internal object JpegMetadata {
    private const val MARKER = 0xFF
    private const val SOI = 0xD8
    private const val SOS = 0xDA
    private const val COMMENT = 0xFE
    private const val HEADER_BYTES = 4
    private val APP_METADATA = 0xE1..0xEF
    private val STANDALONE = setOf(0x01) + (0xD0..0xD7)

    /** The JPEG without metadata, or null when [jpeg] is not a JPEG this can read. */
    fun strip(jpeg: ByteArray): ByteArray? {
        if (jpeg.size < HEADER_BYTES || jpeg.u(0) != MARKER || jpeg.u(1) != SOI) return null
        val out = ByteArrayOutputStream()
        out.write(jpeg, 0, 2)
        var at = 2
        while (at in 2 until jpeg.size - 1 && jpeg.u(at + 1) != SOS) {
            val end = segmentEnd(jpeg, at)
            if (end > at && keeps(jpeg.u(at + 1))) out.write(jpeg, at, end - at)
            at = end
        }
        val reachedImage = at in 2 until jpeg.size - 1 && jpeg.u(at) == MARKER
        return if (reachedImage) out.apply { write(jpeg, at, jpeg.size - at) }.toByteArray() else null
    }

    /** Where the segment starting at [at] ends, or -1 when it is malformed. */
    private fun segmentEnd(
        jpeg: ByteArray,
        at: Int,
    ): Int =
        when {
            jpeg.u(at) != MARKER -> -1
            jpeg.u(at + 1) in STANDALONE -> at + 2
            at + HEADER_BYTES > jpeg.size -> -1
            else -> {
                val end = at + 2 + ((jpeg.u(at + 2) shl Byte.SIZE_BITS) or jpeg.u(at + HEADER_BYTES - 1))
                end.takeIf { it >= at + HEADER_BYTES && it <= jpeg.size } ?: -1
            }
        }

    private fun keeps(marker: Int): Boolean = marker !in APP_METADATA && marker != COMMENT

    private fun ByteArray.u(index: Int): Int = this[index].toInt() and MARKER
}
