package org.intelehealth.cms.core

import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CmsBuilderPinsTest {
    private val goodPin = "sha256/" + "A".repeat(43) + "="

    private fun builder(pins: Map<String, Set<String>>) =
        CmsBuilder().apply {
            environment = Environment.Production("https://cms.example.org", "IN")
            fiduciaryId = "fid-1"
            jurisdiction = DpdpIndia
            certificatePins.putAll(pins)
        }

    @Test
    fun validPinsAreKept() {
        val settings = builder(mapOf("cms.example.org" to setOf(goodPin))).build()

        assertEquals(setOf(goodPin), settings.certificatePins["cms.example.org"])
    }

    @Test
    fun aBadPinHostOrEmptyListStopsTheBuild() {
        assertThrows(IllegalArgumentException::class.java) {
            builder(mapOf("cms.example.org" to setOf(goodPin, "sha1/abc"))).build()
        }
        assertThrows(IllegalArgumentException::class.java) {
            builder(mapOf("not a host" to setOf(goodPin))).build()
        }
        assertThrows(IllegalArgumentException::class.java) {
            builder(mapOf("cms.example.org" to emptySet())).build()
        }
    }
}
