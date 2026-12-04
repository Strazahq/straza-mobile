package dev.straza.approver.shared.security

import dev.straza.approver.shared.ui.keyCreationFailedMessage
import dev.straza.approver.shared.ui.signFailedNotice
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.value
import platform.CoreFoundation.CFErrorCreate
import platform.CoreFoundation.CFErrorRefVar
import platform.CoreFoundation.kCFErrorDomainOSStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** KeyCreationFailedIosTest pins the code the key store writes to the code the pairing sentence and the sign notice keep. */
@OptIn(ExperimentalForeignApi::class)
class KeyCreationFailedIosTest {

    @Test
    fun theKeyStoreErrorCodeReachesThePairingSentence() {
        val suffix = memScoped {
            val error = alloc<CFErrorRefVar>()
            error.value = CFErrorCreate(null, kCFErrorDomainOSStatus, -25293, null)
            error.describe()
        }
        val message = keyCreationFailedMessage("Face ID or Touch ID", "key generation failed$suffix")
        assertTrue(message.endsWith("then try again. (code -25293)"), message)
    }

    @Test
    fun theKeyStoreErrorCodeReachesTheSignNotice() {
        val suffix = memScoped {
            val error = alloc<CFErrorRefVar>()
            error.value = CFErrorCreate(null, kCFErrorDomainOSStatus, -128, null)
            error.describe()
        }
        val notice = signFailedNotice("Nothing was submitted", biometryLocked = false, detail = "could not sign with the device key$suffix")
        assertEquals("Nothing was submitted (not authenticated, code -128).", notice)
    }
}
