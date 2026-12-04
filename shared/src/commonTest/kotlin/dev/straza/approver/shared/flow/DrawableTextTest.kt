package dev.straza.approver.shared.flow

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrawableTextTest {

    @Test
    fun `plain text and visible punctuation are drawable`() {
        assertTrue(DrawableText.isDrawable("alice@corp.example · prod-db-admin"))
        assertTrue(DrawableText.isDrawable("Zürich ünd ½"))
        assertTrue(DrawableText.isDrawable(""))
    }

    @Test
    fun `control format separator private and surrogate characters are not`() {
        for (bad in listOf("a\nb", "a\tb", "a\r", "a\u0007", "a\u202Eb", "a\u200Bb", "a\u2028b", "a\u2029b", "a\uE000")) {
            assertFalse(DrawableText.isDrawable(bad), bad)
        }
    }

    @Test
    fun `an emoji or pictograph from U+1F000 to U+1FAFF is drawable`() {
        // U+1F44D, U+1F680, U+1F000, U+1FAFF, a flag of two regional indicators, a skin tone.
        for (ok in listOf("\uD83D\uDC4D", "ship \uD83D\uDE80 now", "\uD83C\uDC00", "\uD83E\uDEFF",
            "\uD83C\uDDE8\uD83C\uDDFF", "\uD83D\uDC4D\uD83C\uDFFD")) {
            assertTrue(DrawableText.isDrawable(ok), ok)
        }
    }

    @Test
    fun `a lone or reversed half of a pair is not drawable`() {
        for (bad in listOf("\uD83D", "a\uD83D", "\uD83Da", "\uDC4D", "\uDC4D\uD83D", "\uD83D\uD83D\uDC4D", "\uD83D\uDC4D\uDC4D")) {
            assertFalse(DrawableText.isDrawable(bad), bad)
        }
    }

    @Test
    fun `a pair outside U+1F000 to U+1FAFF is not drawable`() {
        val outside = listOf(
            "\uD83B\uDFFF", // U+1EFFF, one below
            "\uD83E\uDF00", // U+1FB00, one above
            "\uD800\uDC00", // U+10000
            "\uD834\uDD1E", // U+1D11E
            "\uDB40\uDC41", // U+E0041, a tag
            "\uDB40\uDD00", // U+E0100, a variation selector
            "\uDB80\uDC00", // U+F0000, private use
            "\uDBFF\uDFFD", // U+10FFFD, private use
        )
        for (bad in outside) {
            assertFalse(DrawableText.isDrawable(bad), bad)
            assertFalse(DrawableText.isDrawable("\uD83D\uDC4D$bad"), bad)
        }
    }

    @Test
    fun `an emoji joined by a zero width joiner or next to a hidden character is not drawable`() {
        assertFalse(DrawableText.isDrawable("\uD83D\uDC69\u200D\uD83D\uDCBB"))
        assertFalse(DrawableText.isDrawable("\uD83D\uDC4D\u202E"))
        assertFalse(DrawableText.isDrawable("\uD83D\uDC4D\n\uD83D\uDC4D"))
    }
}
