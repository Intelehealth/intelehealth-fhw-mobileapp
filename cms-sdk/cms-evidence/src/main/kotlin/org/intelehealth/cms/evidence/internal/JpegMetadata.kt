package org.intelehealth.cms.evidence.internal

import java.io.ByteArrayOutputStream

/**
 * Removes metadata from a JPEG without decoding it: every APP1 to APP15 segment (EXIF with GPS,
 * XMP, IPTC and the like) and every comment, including those between the scans of a progressive
 * JPEG, and anything after the end of the image (e.g. a Motion Photo video or an Ultra HDR gain
 * map). APP0 (JFIF), the tables and the image data stay as they are; fill bytes before a marker
 * are dropped. A file it cannot walk to its end-of-image marker is refused rather than kept with
 * its metadata.
 */
internal object JpegMetadata {
    private const val MARKER = 0xFF
    private const val SOI = 0xD8
    private const val EOI = 0xD9
    private const val SOS = 0xDA
    private const val COMMENT = 0xFE
    private const val STUFFED = 0x00
    private const val HEADER_BYTES = 4
    private const val MALFORMED = -1

    /** Returned once the end-of-image marker is copied. */
    private const val DONE = Int.MAX_VALUE
    private val APP_METADATA = 0xE1..0xEF
    private val RESTART = 0xD0..0xD7
    private val STANDALONE = setOf(0x01) + RESTART

    /** The JPEG without metadata, or null when [jpeg] is not a JPEG this can read. */
    fun strip(jpeg: ByteArray): ByteArray? {
        if (jpeg.size < HEADER_BYTES || jpeg.u(0) != MARKER || jpeg.u(1) != SOI) return null
        val out = ByteArrayOutputStream()
        out.write(jpeg, 0, 2)
        var at = 2
        while (at in 2 until jpeg.size) at = copySegment(jpeg, skipFill(jpeg, at), out)
        return out.takeIf { at == DONE }?.toByteArray()
    }

    /** Copies the segment at [at] unless it is metadata; returns where the next one starts. */
    private fun copySegment(
        jpeg: ByteArray,
        at: Int,
        out: ByteArrayOutputStream,
    ): Int =
        when {
            at + 1 >= jpeg.size || jpeg.u(at) != MARKER -> MALFORMED
            jpeg.u(at + 1) == EOI -> DONE.also { out.write(jpeg, at, 2) }
            jpeg.u(at + 1) == SOS -> copyScan(jpeg, at, out)
            else ->
                segmentEnd(jpeg, at).also { end ->
                    if (end > at && keeps(jpeg.u(at + 1))) out.write(jpeg, at, end - at)
                }
        }

    /** A scan header and its image data, up to the next marker that is not part of the data. */
    private fun copyScan(
        jpeg: ByteArray,
        at: Int,
        out: ByteArrayOutputStream,
    ): Int {
        val headerEnd = segmentEnd(jpeg, at)
        val dataEnd = if (headerEnd < 0) MALFORMED else dataEnd(jpeg, headerEnd)
        if (dataEnd > at) out.write(jpeg, at, dataEnd - at)
        return dataEnd
    }

    /** Image data runs until an 0xFF that is neither stuffed (FF 00) nor a restart marker. */
    private fun dataEnd(
        jpeg: ByteArray,
        from: Int,
    ): Int {
        var i = from
        while (i < jpeg.size - 1 && !isMarkerAt(jpeg, i)) i++
        return if (i < jpeg.size - 1) i else MALFORMED
    }

    private fun isMarkerAt(
        jpeg: ByteArray,
        i: Int,
    ): Boolean = jpeg.u(i) == MARKER && jpeg.u(i + 1).let { it != STUFFED && it !in RESTART }

    /** Fill bytes: any number of 0xFF may come before a marker. */
    private fun skipFill(
        jpeg: ByteArray,
        at: Int,
    ): Int {
        var i = at
        while (i + 1 < jpeg.size && jpeg.u(i) == MARKER && jpeg.u(i + 1) == MARKER) i++
        return i
    }

    /** Where the segment starting at [at] ends, or [MALFORMED]. */
    private fun segmentEnd(
        jpeg: ByteArray,
        at: Int,
    ): Int =
        when {
            jpeg.u(at + 1) in STANDALONE -> at + 2
            at + HEADER_BYTES > jpeg.size -> MALFORMED
            else -> {
                val end = at + 2 + ((jpeg.u(at + 2) shl Byte.SIZE_BITS) or jpeg.u(at + HEADER_BYTES - 1))
                end.takeIf { it >= at + HEADER_BYTES && it <= jpeg.size } ?: MALFORMED
            }
        }

    private fun keeps(marker: Int): Boolean = marker !in APP_METADATA && marker != COMMENT

    private fun ByteArray.u(index: Int): Int = this[index].toInt() and MARKER
}
