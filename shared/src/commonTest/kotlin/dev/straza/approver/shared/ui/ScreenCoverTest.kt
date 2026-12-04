package dev.straza.approver.shared.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenCoverTest {

    private fun cover(active: Boolean, inBackground: Boolean, captured: Boolean, signing: Boolean) =
        screenCover(active = active, inBackground = inBackground, captured = captured, signing = signing)

    @Test
    fun `an active app that is not captured shows no cover`() {
        assertEquals(ScreenCover.None, cover(active = true, inBackground = false, captured = false, signing = false))
        assertEquals(ScreenCover.None, cover(active = true, inBackground = false, captured = false, signing = true))
    }

    @Test
    fun `an inactive app is covered so the app switcher and Control Centre show no request`() {
        assertEquals(ScreenCover.Plain, cover(active = false, inBackground = false, captured = false, signing = false))
    }

    @Test
    fun `an inactive app with a signature in flight stays uncovered while Face ID is up`() {
        assertEquals(ScreenCover.None, cover(active = false, inBackground = false, captured = false, signing = true))
    }

    @Test
    fun `a background app is covered even while a signature is in flight`() {
        assertEquals(ScreenCover.Plain, cover(active = false, inBackground = true, captured = false, signing = false))
        assertEquals(ScreenCover.Plain, cover(active = false, inBackground = true, captured = false, signing = true))
    }

    @Test
    fun `background wins over a stale active flag`() {
        assertEquals(ScreenCover.Plain, cover(active = true, inBackground = true, captured = false, signing = false))
        assertEquals(ScreenCover.Plain, cover(active = true, inBackground = true, captured = false, signing = true))
    }

    @Test
    fun `capture wins over every other input`() {
        for (active in listOf(true, false)) {
            for (inBackground in listOf(true, false)) {
                for (signing in listOf(true, false)) {
                    assertEquals(
                        ScreenCover.Captured,
                        cover(active = active, inBackground = inBackground, captured = true, signing = signing),
                        "active=$active inBackground=$inBackground signing=$signing",
                    )
                }
            }
        }
    }

    @Test
    fun `every combination of the four inputs has the expected cover`() {
        val none = ScreenCover.None
        val plain = ScreenCover.Plain
        val captured = ScreenCover.Captured
        // active, inBackground, captured, signing, expected
        val table = listOf(
            listOf(true, false, false, false, none),
            listOf(true, false, false, true, none),
            listOf(true, false, true, false, captured),
            listOf(true, false, true, true, captured),
            listOf(true, true, false, false, plain),
            listOf(true, true, false, true, plain),
            listOf(true, true, true, false, captured),
            listOf(true, true, true, true, captured),
            listOf(false, false, false, false, plain),
            listOf(false, false, false, true, none),
            listOf(false, false, true, false, captured),
            listOf(false, false, true, true, captured),
            listOf(false, true, false, false, plain),
            listOf(false, true, false, true, plain),
            listOf(false, true, true, false, captured),
            listOf(false, true, true, true, captured),
        )
        assertEquals(16, table.map { it.take(4) }.toSet().size)
        for (row in table) {
            val (active, inBackground, isCaptured, signing) = row.take(4).map { it as Boolean }
            assertEquals(
                row[4],
                cover(active = active, inBackground = inBackground, captured = isCaptured, signing = signing),
                "active=$active inBackground=$inBackground captured=$isCaptured signing=$signing",
            )
        }
    }

    @Test
    fun `the capture cover says what happened and what to do`() {
        assertEquals("Screen recording is on", ScreenCover.Captured.title)
        assertEquals(
            "Straza hides requests while the screen is recorded or mirrored. " +
                "Stop the recording or the mirroring to continue.",
            ScreenCover.Captured.body,
        )
    }
}
