package dev.straza.approver.shared.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class KeyCreationFailedTest {

    @Test
    fun `the iOS sentence keeps the Security framework code at the end`() {
        assertEquals(
            "This phone could not create its signing key. Check that Face ID or Touch ID is set up, " +
                "then try again. (code -25293)",
            keyCreationFailedMessage(
                setUp = "Face ID or Touch ID",
                detail = "Secure Enclave key generation failed - refusing to fall back to a " +
                    "software key (CFError code -25293)",
            ),
        )
    }

    @Test
    fun `no other words of the exception reach the screen`() {
        val message = keyCreationFailedMessage(
            setUp = "Face ID or Touch ID",
            detail = "could not build the key access control (CFError code -50)",
        )
        assertFalse("access control" in message, message)
        assertFalse("CFError" in message, message)
        assertEquals(" (code -50)", message.substringAfter("try again."))
    }

    @Test
    fun `a detail without a code gives the sentence alone`() {
        val expected = "This phone could not create its signing key. Check that a screen lock is set up, then try again."
        assertEquals(expected, keyCreationFailedMessage(setUp = "a screen lock", detail = null))
        assertEquals(expected, keyCreationFailedMessage(setUp = "a screen lock", detail = "could not derive the public key"))
        assertEquals(expected, keyCreationFailedMessage(setUp = "a screen lock", detail = ""))
    }

    @Test
    fun `a positive code is kept as it is`() {
        val message = keyCreationFailedMessage(setUp = "Face ID or Touch ID", detail = "failed (CFError code 4)")
        assertEquals(" (code 4)", message.substringAfter("try again."))
    }

    private val locked = "Face ID or Touch ID is locked after too many failed tries. " +
        "Lock your phone, unlock it with your passcode, then try again."

    @Test
    fun `a locked Face ID says how to unlock it for a decision and a renewal alike`() {
        val detail = "could not sign with the device key (CFError code -8)"
        assertEquals(locked, signFailedNotice("Nothing was submitted", biometryLocked = true, detail = detail))
        assertEquals(locked, signFailedNotice("Nothing was renewed", biometryLocked = true, detail = detail))
        assertEquals(locked, signFailedNotice("Nothing was submitted", biometryLocked = true, detail = null))
    }

    @Test
    fun `a failed signature keeps its code after today's words`() {
        assertEquals(
            "Nothing was submitted (not authenticated, code -128).",
            signFailedNotice("Nothing was submitted", biometryLocked = false, detail = "could not sign with the device key (CFError code -128)"),
        )
        assertEquals(
            "Nothing was renewed (not authenticated, code -2).",
            signFailedNotice("Nothing was renewed", biometryLocked = false, detail = "could not sign with the device key (CFError code -2)"),
        )
    }

    @Test
    fun `an unknown code is shown as it is and no other words of the exception reach the screen`() {
        val notice = signFailedNotice("Nothing was submitted", biometryLocked = false, detail = "could not sign with the device key (CFError code 31337)")
        assertEquals("Nothing was submitted (not authenticated, code 31337).", notice)
        assertFalse("device key" in notice, notice)
        assertFalse("CFError" in notice, notice)
    }

    @Test
    fun `a failure without a code gives today's sentence`() {
        for (detail in listOf(null, "", "no device key - the device is not enrolled", "device key lookup failed (OSStatus -25300)")) {
            assertEquals("Nothing was submitted (not authenticated).", signFailedNotice("Nothing was submitted", false, detail), detail)
            assertEquals("Nothing was renewed (not authenticated).", signFailedNotice("Nothing was renewed", false, detail), detail)
        }
    }
}
