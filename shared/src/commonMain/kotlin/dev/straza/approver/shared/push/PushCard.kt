package dev.straza.approver.shared.push

import dev.straza.approver.shared.flow.RelativeTime
import dev.straza.approver.shared.net.PushKind
import dev.straza.approver.shared.ui.DeploymentSummary

/**
 * PushCard is the Push service screen's status card: label and value rows, an
 * optional footer line, and the paired count with the deployments that took no
 * route. It stays the same size whatever the number of deployments.
 */
data class PushCard(
    val rows: List<Row>,
    val footer: String? = null,
    val deployments: Deployments? = null,
) {
    enum class Tone { PLAIN, GOOD, WARN, BAD }

    data class Row(val label: String, val value: String, val tone: Tone = Tone.PLAIN)

    /** Deployments is the paired count and the deployments that could not be reached, the open one first, which the row lists on a tap. */
    data class Deployments(val paired: Int, val notReached: List<Item>) {
        /** Item is one deployment that took no route. [isOpen] marks the one open now. */
        data class Item(val deployment: DeploymentSummary, val isOpen: Boolean = false)
    }

    companion object {
        private const val OPEN_ONLY = "The app checks for requests only while it is open."
        private const val APPLE_PUSH = "Apple push"

        /** of builds the card for [s] at [nowEpochSeconds]. */
        fun of(s: PushSettingsUi, nowEpochSeconds: Long): PushCard {
            if (s.consent != PushConsent.GRANTED) return PushCard(listOf(state("Off")), OPEN_ONLY)
            when (s.osAlerts) {
                OsAlerts.BLOCKED -> return PushCard(
                    listOf(state("Blocked by iOS", Tone.WARN)),
                    "Turn on notifications for Straza in iOS Settings.",
                )
                OsAlerts.NOT_ASKED -> return PushCard(listOf(state("Waiting for your answer to iOS")))
                OsAlerts.ALLOWED -> Unit
            }
            // Only Android resolves a transport. A route that stands after it
            // fell to polling is being torn down.
            val polling = s.transportPickerAvailable && s.effective == PushTransport.POLL_ONLY
            // With several paired, an open deployment that took no route is
            // one more not reached, and the card is On while another took it.
            val openMissed = s.openDeployment?.takeIf { s.pairedCount >= 2 && s.status is PushRouteStatus.Unreached }
            val othersReached = openMissed != null && s.pairedCount - s.notReached.size - 1 > 0
            val rows = mutableListOf<Row>()
            var footer: String? = null
            when (val st = s.status) {
                is PushRouteStatus.Registered ->
                    if (polling) {
                        rows += state("Switching to polling")
                    } else {
                        rows += state("On", Tone.GOOD)
                        rows += Row("Through", through(st.route))
                    }
                is PushRouteStatus.Rejected -> {
                    rows += state("Refused by the server", Tone.BAD)
                    rows += Row("Why", "\"${st.serverMessage}\"")
                    footer = "Allow this push host in approval.push.allowedPushHosts on the server."
                }
                is PushRouteStatus.Unreached ->
                    if (othersReached) {
                        rows += state("On", Tone.GOOD)
                        if (!s.transportPickerAvailable) rows += Row("Through", APPLE_PUSH)
                    } else {
                        rows += state("Not set up", Tone.WARN)
                        // What follows the colon is a platform error code, no help to the person.
                        rows += Row("Why", st.why.substringBefore(": "))
                        footer = "Tries again when the app opens."
                    }
                is PushRouteStatus.Unavailable -> {
                    rows += state("Cannot reach this phone", Tone.BAD)
                    rows += Row("Why", st.why)
                    footer = "Pick UnifiedPush above to get alerts in the background."
                }
                PushRouteStatus.None -> when {
                    polling -> {
                        rows += state("Off, polling")
                        footer = OPEN_ONLY
                    }
                    s.tokenFailure != null -> {
                        rows += state("Not set up", Tone.WARN)
                        rows += Row("Why", "iOS gave no push token (${s.tokenFailure})")
                        footer = "Tries again by itself."
                    }
                    else -> rows += state("Setting up")
                }
            }
            if (s.status is PushRouteStatus.Registered) {
                RelativeTime.label(s.lastRegisteredEpochSeconds, nowEpochSeconds)?.let { rows += Row("Set up", it) }
            }
            if (s.tracksDeliveries && !polling) {
                rows += Row("Last alert", RelativeTime.label(s.lastDeliveryEpochSeconds, nowEpochSeconds) ?: "none yet")
            }
            if (s.focusMayHold) rows += Row("Focus", "Time-sensitive alerts are off", Tone.WARN)
            val deployments = if (s.pairedCount >= 2) {
                val missed = listOfNotNull(openMissed?.let { Deployments.Item(it, isOpen = true) }) +
                    s.notReached.map { Deployments.Item(it) }
                Deployments(s.pairedCount, missed)
            } else {
                null
            }
            return PushCard(rows, footer, deployments)
        }

        private fun state(value: String, tone: Tone = Tone.PLAIN) = Row("State", value, tone)

        private fun through(route: PushRoute): String = when (route.kind) {
            PushKind.UNIFIEDPUSH -> hostOf(route.tokenOrEndpoint)
            PushKind.FCM -> "Google push"
            PushKind.APNS -> APPLE_PUSH
            PushKind.WEBPUSH -> "Web push"
        }

        /** The endpoint's host, for display. The full URL is long and mostly secret-shaped. */
        private fun hostOf(endpoint: String): String =
            endpoint.substringAfter("://", endpoint).substringBefore("/").ifEmpty { "your distributor" }
    }
}
