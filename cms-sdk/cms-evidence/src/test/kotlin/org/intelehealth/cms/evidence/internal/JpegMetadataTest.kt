package org.intelehealth.cms.evidence.internal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JpegMetadataTest {
    companion object {
        private fun segment(
            marker: Int,
            payload: ByteArray,
        ): ByteArray {
            val length = payload.size + 2
            return byteArrayOf(0xFF.toByte(), marker.toByte(), (length shr 8).toByte(), length.toByte()) + payload
        }

        private val START = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
        private val JFIF = segment(0xE0, "JFIF\u0000xxxxxxxxx".encodeToByteArray())
        private val TABLE = segment(0xDB, ByteArray(5) { 1 })
        private val SCAN =
            segment(0xDA, ByteArray(6) { 2 }) + byteArrayOf(9, 9, 9, 0xFF.toByte(), 0xD9.toByte())

        /** A small JPEG with EXIF (GPS), XMP and a comment around the parts that matter. */
        fun withGps(): ByteArray =
            START + JFIF + segment(0xE1, "Exif\u0000\u0000GPS 28.6N 77.2E".encodeToByteArray()) + TABLE +
                segment(0xE1, "http://ns.adobe.com/xap/1.0/ GPS".encodeToByteArray()) +
                segment(0xFE, "taken at GPS".encodeToByteArray()) + SCAN
    }

    @Test
    fun removesExifXmpAndCommentsAndKeepsTheImage() {
        assertArrayEquals(START + JFIF + TABLE + SCAN, JpegMetadata.strip(withGps()))
    }

    @Test
    fun dropsMetadataBetweenScansAndAnythingAfterTheImage() {
        // Image data with a stuffed 0xFF and a restart marker, which belong to the data.
        val data = byteArrayOf(5, 0xFF.toByte(), 0x00, 0xFF.toByte(), 0xD0.toByte(), 6)
        val firstScan = segment(0xDA, ByteArray(6) { 2 }) + data
        val comment = segment(0xFE, "GPS between scans".encodeToByteArray())
        val motionPhoto = "ftypmp42 video".encodeToByteArray()

        val stripped = JpegMetadata.strip(START + JFIF + TABLE + firstScan + comment + TABLE + SCAN + motionPhoto)

        assertArrayEquals(START + JFIF + TABLE + firstScan + TABLE + SCAN, stripped)
    }

    @Test
    fun acceptsFillBytesBeforeAMarker() {
        val fill = byteArrayOf(0xFF.toByte(), 0xFF.toByte())

        assertArrayEquals(START + JFIF + TABLE + SCAN, JpegMetadata.strip(START + fill + JFIF + fill + TABLE + SCAN))
    }

    @Test
    fun refusesWhatItCannotRead() {
        assertNull(JpegMetadata.strip(ByteArray(10) { 7 }))
        assertNull(JpegMetadata.strip(START + segment(0xE1, ByteArray(4)).copyOf(5)))
        assertNull(JpegMetadata.strip(START + JFIF))
    }
}
