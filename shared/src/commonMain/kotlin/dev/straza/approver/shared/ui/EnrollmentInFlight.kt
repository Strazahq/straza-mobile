package dev.straza.approver.shared.ui

import dev.straza.approver.shared.flow.StartupDecision

/**
 * Whether the person is in the middle of pairing: the viewfinder is open, or a
 * scanned or typed code is being processed.
 *
 * The foreground re-read of the enrollment store must leave such a screen
 * alone. A system sheet (the camera permission ask, a call banner) bounces the
 * app through background and foreground, and the re-read would otherwise
 * replace the viewfinder the granted permission just opened. The scan ends in
 * an enroll or a cancel, and both re-read the store. A replace prompt is not in
 * flight: its payload does not survive a foreground, so the prompt is rebuilt.
 */
fun enrollmentInFlight(state: UiState): Boolean =
    (state as? UiState.NeedsEnrollment)?.let { it.scanning || it.busy } == true

/**
 * keepsPairingScreen is true when the foreground re-read that reached [decision]
 * must leave the pairing screen in [state] as it is.
 *
 * A pairing in flight stays. So does the pairing screen with its error and
 * typed code, when the store is still empty or when the person came to the
 * screen to add a deployment, until the person scans, enrolls or leaves. A key
 * that died always wins, a replace prompt is rebuilt, and the cold start
 * screen gives way to a stored deployment.
 */
fun keepsPairingScreen(state: UiState, decision: StartupDecision): Boolean {
    val pairing = state as? UiState.NeedsEnrollment ?: return false
    return when {
        decision is StartupDecision.Converge -> false
        enrollmentInFlight(pairing) -> true
        pairing.confirmReplace != null -> false
        else -> decision is StartupDecision.Enroll || pairing.hasDeployments
    }
}
