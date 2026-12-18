package org.intelehealth.app.utilities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhysicalExamImageLabelTest {

    private fun filter(typed: String): CharSequence? =
        PhysicalExamImageLabel.USER_LABEL_INPUT_FILTER.filter(typed, 0, typed.length, null, 0, 0)

    @Test
    fun allowedTextIsKeptAsTyped() {
        listOf(
            "Physical Examination",
            "Patient123",
            "Normal examination, no swelling.",
            "ABC 123, XYZ."
        ).forEach {
            assertNull(it, filter(it))
            assertEquals(it, PhysicalExamImageLabel.removeDisallowedChars(it))
        }
    }

    @Test
    fun marathiIsKeptAsTyped() {
        listOf(
            "डाव्या हातावर सूज",       // vowel signs
            "क्षयरोग, जखम.",            // joined letters (half-letter sign)
            "२ सेमी जखम।",             // Marathi digits and full stop
            "Left हात 2cm"             // mixed with English
        ).forEach {
            assertNull(it, filter(it))
            assertEquals(it, PhysicalExamImageLabel.removeDisallowedChars(it))
        }
    }

    @Test
    fun marathiWithEmojisKeepsOnlyMarathi() {
        assertEquals("हात सूज", filter("हात😊 सूज❤️").toString())
        assertEquals("जखम", filter("जखम@#_").toString())
    }

    @Test
    fun emojisAreRemoved() {
        assertEquals("", filter("😊").toString())
        assertEquals("", filter("❤️").toString())
        assertEquals("Abc", filter("Abc👍🙄🎁🙄✨🙄").toString())
    }

    @Test
    fun specialCharactersAreRemoved() {
        assertEquals("", filter("@#$%&*_-|/!?()'\"").toString())
        assertEquals("Leftarm", filter("Left_arm").toString())
        assertEquals("Leftarm", filter("Left-arm").toString())
    }

    @Test
    fun newLineAndTabAreRemoved() {
        assertEquals("Line1Line2", filter("Line1\nLine2").toString())
        assertEquals("ab", filter("a\tb").toString())
    }

    @Test
    fun pastedTextKeepsOnlyAllowedPart() {
        assertEquals("Swelling  2cm, leftside.", filter("Swelling 😊 2cm, left_side.").toString())
    }

    @Test
    fun onlyTheInsertedRangeIsFiltered() {
        val source = "xx@yy"
        assertNull(PhysicalExamImageLabel.USER_LABEL_INPUT_FILTER.filter(source, 3, 5, null, 0, 0))
        assertEquals("yy", PhysicalExamImageLabel.USER_LABEL_INPUT_FILTER.filter(source, 2, 5, null, 0, 0).toString())
    }

    @Test
    fun savedCommentDropsDisallowedCharacters() {
        assertEquals("Head - Injury | Abc", PhysicalExamImageLabel.buildComment("Head - Injury", "Abc👍🙄"))
        assertEquals("Head - Injury", PhysicalExamImageLabel.buildComment("Head - Injury", "😊❤️"))
        assertEquals("Head - Injury", PhysicalExamImageLabel.buildComment("Head - Injury", null))
        assertEquals("Head - Injury | Left arm, 2cm.", PhysicalExamImageLabel.buildComment("Head - Injury", " Left arm, 2cm. "))
        assertEquals("Head - Injury | डाव्या हातावर सूज", PhysicalExamImageLabel.buildComment("Head - Injury", "डाव्या हातावर सूज😊"))
    }
}
