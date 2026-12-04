package dev.straza.approver.shared.flow

import dev.straza.approver.shared.security.Enrollment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NewerTokenTest {

    private val sent = Enrollment("apd_1", "old", listOf("https://a.example"), null, "pixel", projectId = "p1", keyRef = "p1")

    @Test
    fun `the same token in the store leaves the rejection standing`() {
        assertNull(newerStoredToken(sent, sent))
    }

    @Test
    fun `a different token for the same device is the one to adopt`() {
        val stored = sent.copy(deviceToken = "fresh", tokenExpiresAtEpochSeconds = 1_789_000_000L)
        assertEquals(stored, newerStoredToken(sent, stored))
    }

    @Test
    fun `a deployment paired again under a new device id is not adopted`() {
        assertNull(newerStoredToken(sent, sent.copy(approverDeviceId = "apd_2", deviceToken = "theirs")))
    }

    @Test
    fun `a record gone from the store leaves the rejection standing`() {
        assertNull(newerStoredToken(sent, null))
    }
}
