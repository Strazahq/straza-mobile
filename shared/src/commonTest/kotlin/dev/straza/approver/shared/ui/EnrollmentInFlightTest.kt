package dev.straza.approver.shared.ui

import dev.straza.approver.shared.flow.ApprovalScreen
import dev.straza.approver.shared.flow.StartupDecision
import dev.straza.approver.shared.security.Enrollment
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnrollmentInFlightTest {

    @Test
    fun `an open viewfinder is in flight with or without deployments`() {
        assertTrue(enrollmentInFlight(UiState.NeedsEnrollment(scanning = true)))
        assertTrue(enrollmentInFlight(UiState.NeedsEnrollment(scanning = true, hasDeployments = true)))
    }

    @Test
    fun `a scanned or typed code being processed is in flight`() {
        assertTrue(enrollmentInFlight(UiState.NeedsEnrollment(busy = true)))
        assertTrue(enrollmentInFlight(UiState.NeedsEnrollment(busy = true, scanning = true, hasDeployments = true)))
    }

    @Test
    fun `an idle pairing screen is not in flight even with an error or deployments`() {
        assertFalse(enrollmentInFlight(UiState.NeedsEnrollment()))
        assertFalse(enrollmentInFlight(UiState.NeedsEnrollment(error = "Camera access is needed to scan the enrollment code.")))
        assertFalse(enrollmentInFlight(UiState.NeedsEnrollment(hasDeployments = true)))
    }

    @Test
    fun `a replace prompt is not in flight because its payload does not survive a foreground`() {
        val prompt = ReplacePrompt(existingName = "prod", claimedName = "prod")
        assertFalse(enrollmentInFlight(UiState.NeedsEnrollment(confirmReplace = prompt, hasDeployments = true)))
    }

    @Test
    fun `no other screen is in flight`() {
        assertFalse(enrollmentInFlight(UiState.Approvals(screen = ApprovalScreen.Loading)))
    }

    private val stored = StartupDecision.Proceed(
        Enrollment(
            approverDeviceId = "apd_1",
            deviceToken = "token",
            servers = listOf("https://straza.example.com"),
            pin = null,
            deviceName = "test-device",
        ),
    )
    private val deadKey = StartupDecision.Converge("This device's key is missing.")
    private val failed = "This phone could not create its signing key."

    @Test
    fun `a first pairing error stays when the store is still empty`() {
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(error = failed), StartupDecision.Enroll))
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(), StartupDecision.Enroll))
    }

    @Test
    fun `the add screen stays with its error while other deployments are stored`() {
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(error = failed, hasDeployments = true), stored))
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(hasDeployments = true), stored))
    }

    @Test
    fun `a stored deployment replaces the cold start screen and a startup error`() {
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(), stored))
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(error = "The stored pairing could not be read."), stored))
    }

    @Test
    fun `a pairing in flight stays whatever the store holds`() {
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(scanning = true), stored))
        assertTrue(keepsPairingScreen(UiState.NeedsEnrollment(busy = true), StartupDecision.Enroll))
    }

    @Test
    fun `a dead key replaces every pairing screen`() {
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(error = failed), deadKey))
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(error = failed, hasDeployments = true), deadKey))
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(scanning = true, hasDeployments = true), deadKey))
    }

    @Test
    fun `a replace prompt is rebuilt`() {
        val prompt = ReplacePrompt(existingName = "prod", claimedName = "prod")
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(confirmReplace = prompt, hasDeployments = true), stored))
        assertFalse(keepsPairingScreen(UiState.NeedsEnrollment(confirmReplace = prompt), StartupDecision.Enroll))
    }

    @Test
    fun `no other screen is kept`() {
        assertFalse(keepsPairingScreen(UiState.Approvals(screen = ApprovalScreen.Loading), stored))
        assertFalse(keepsPairingScreen(UiState.Approvals(screen = ApprovalScreen.Loading), StartupDecision.Enroll))
    }
}
