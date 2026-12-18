package org.intelehealth.app.activities.prescription.thermalprinter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintSlipSectionsTest {

    @Test
    fun allVitalsAreListedInOrder() {
        assertEquals(
            "<b id=\"vitals_heading\">* Vitals</b><br><id=\"vitals\" style=\"font-size:12pt;margin:0px; padding: 0px;\">" +
                    "-Height (cm): 170 <br> -Weight (kg): 70 <br> -BMI: 24.22 <br> -BP: 120/80 <br> -Pulse (bpm): 72" +
                    " <br> -Temperature (F): 98.6 <br> -SpO2 (%): 98 <br> -Respiratory Rate: 16 <br><br>",
            PrintSlipSections.vitals("170", "70", "120", "80", "72", "98.6", true, "98", "16")
        )
    }

    @Test
    fun missingVitalsShowNa() {
        val html = PrintSlipSections.vitals(null, "70", null, null, "", null, true, " ", "null")
        listOf("Height (cm)", "BMI", "BP", "Pulse (bpm)", "Temperature (F)", "SpO2 (%)")
            .forEach { assertTrue(it, html.contains("-$it: NA <br>")) }
        assertTrue(html.contains("-Weight (kg): 70 <br>"))
        assertTrue(html.endsWith("-Respiratory Rate: NA <br><br>"))
    }

    @Test
    fun celsiusLabelWhenNotFahrenheit() {
        assertTrue(PrintSlipSections.vitals(null, null, null, null, null, "37", false, null, null)
            .contains("-Temperature (C): 37 <br>"))
    }

    @Test
    fun diagnosticsKeepTheirLabelsAndShowNa() {
        assertEquals(
            "<b id=\"diagnostics_heading\">* Diagnostics</b><br><id=\"diagnostics\" style=\"font-size:12pt;margin:0px; padding: 0px;\">" +
                    "-Glucose (Random): 190 <br> -Glucose (Fasting): NA <br> -Glucose (Post-Prandial): NA <br> -HGB: 11.5" +
                    " <br> -Uric Acid: NA <br> -Total Cholesterol: NA <br> -Diabetes HBA1C: 6.8 <br><br>",
            PrintSlipSections.diagnostics("190", null, "", "11.5", null, "  ", "6.8")
        )
    }

    @Test
    fun bmiNeedsHeightAndWeight() {
        assertEquals("24.22", PrintSlipSections.bmi("170", "70"))
        assertEquals("22.86", PrintSlipSections.bmi("175.5", "70.4"))
        assertNull(PrintSlipSections.bmi(null, "70"))
        assertNull(PrintSlipSections.bmi("170", ""))
        assertNull(PrintSlipSections.bmi("0", "70"))
        assertNull(PrintSlipSections.bmi("abc", "70"))
    }

    @Test
    fun bpIsNullWhenNotTaken() {
        assertEquals("120/80", PrintSlipSections.bp("120", "80"))
        assertEquals("120/NA", PrintSlipSections.bp("120", null))
        assertNull(PrintSlipSections.bp(null, null))
        assertNull(PrintSlipSections.bp("", " "))
    }
}
