package dev.straza.approver.shared.push

import dev.straza.approver.shared.net.PushKind
import dev.straza.approver.shared.push.PushCard.Row
import dev.straza.approver.shared.push.PushCard.Tone
import dev.straza.approver.shared.ui.DeploymentSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushCardTest {

    private val now = 1_000_000L
    private val apns = PushRoute(PushKind.APNS, "apns-address")
    private val alpha = DeploymentSummary("a", "Alpha")
    private val bravo = DeploymentSummary("b", "Bravo")
    private val offline = PushRouteStatus.Unreached("cannot reach the server: NSURLError -1004")

    /** An Android screen with push on, a picker and Google push resolved. */
    private val android = PushSettingsUi(
        fcm = FcmStatus.READY,
        distributors = emptyList(),
        effective = PushTransport.FCM,
        consent = PushConsent.GRANTED,
    )

    /** An iPhone screen with push on and Alpha open: no picker, polling as the unused default, no delivery record. */
    private val ios = PushSettingsUi(
        fcm = FcmStatus.NOT_IN_BUILD,
        distributors = emptyList(),
        consent = PushConsent.GRANTED,
        transportPickerAvailable = false,
        tracksDeliveries = false,
        openDeployment = alpha,
    )

    private fun card(s: PushSettingsUi) = PushCard.of(s, now)

    @Test
    fun pushOffIsOneRowAndTheOpenOnlyFooter() {
        for (consent in listOf(PushConsent.UNDECIDED, PushConsent.DECLINED)) {
            // Nothing else shows while push is off, whatever else is known.
            val c = card(
                android.copy(
                    consent = consent, status = PushRouteStatus.Registered(apns),
                    lastDeliveryEpochSeconds = now, focusMayHold = true, pairedCount = 3,
                ),
            )
            assertEquals(listOf(Row("State", "Off")), c.rows, consent.name)
            assertEquals("The app checks for requests only while it is open.", c.footer)
            assertNull(c.deployments)
        }
    }

    @Test
    fun blockedByIosIsOneWarnRowAndHowToFixIt() {
        val c = card(ios.copy(osAlerts = OsAlerts.BLOCKED, status = PushRouteStatus.Registered(apns), pairedCount = 3))
        assertEquals(listOf(Row("State", "Blocked by iOS", Tone.WARN)), c.rows)
        assertEquals("Turn on notifications for Straza in iOS Settings.", c.footer)
        assertNull(c.deployments)
    }

    @Test
    fun notAskedByIosWaitsForTheAnswer() {
        val c = card(ios.copy(osAlerts = OsAlerts.NOT_ASKED, focusMayHold = true, pairedCount = 3))
        assertEquals(listOf(Row("State", "Waiting for your answer to iOS")), c.rows)
        assertNull(c.footer)
        assertNull(c.deployments)
    }

    @Test
    fun registeredIsOnThroughTheRoutesKind() {
        val expected = mapOf(
            PushRoute(PushKind.UNIFIEDPUSH, "https://ntfy.example/abc") to "ntfy.example",
            PushRoute(PushKind.UNIFIEDPUSH, "") to "your distributor",
            PushRoute(PushKind.FCM, "fcm-token") to "Google push",
            apns to "Apple push",
            PushRoute(PushKind.WEBPUSH, "https://push.example/x") to "Web push",
        )
        for ((route, through) in expected) {
            val c = card(android.copy(status = PushRouteStatus.Registered(route)))
            assertEquals(Row("State", "On", Tone.GOOD), c.rows[0], through)
            assertEquals(Row("Through", through), c.rows[1], through)
            assertNull(c.footer)
        }
    }

    @Test
    fun iosIsOnAlthoughItsUnusedTransportReadsPolling() {
        // iOS has no picker, so the default POLL_ONLY must not read as a teardown.
        val c = card(ios.copy(status = PushRouteStatus.Registered(apns)))
        assertEquals(listOf(Row("State", "On", Tone.GOOD), Row("Through", "Apple push")), c.rows)
    }

    @Test
    fun aRouteLeftAfterAndroidFellToPollingIsSwitching() {
        val c = card(android.copy(effective = PushTransport.POLL_ONLY, status = PushRouteStatus.Registered(apns)))
        assertEquals(Row("State", "Switching to polling"), c.rows[0])
        // Polling brings no alerts, so there is no Last alert to show.
        assertEquals(listOf("State"), c.rows.map { it.label })
        assertNull(c.footer)
    }

    @Test
    fun rejectedQuotesTheServerAndNamesTheSetting() {
        val c = card(android.copy(status = PushRouteStatus.Rejected(apns, "push host not allowed")))
        assertEquals(Row("State", "Refused by the server", Tone.BAD), c.rows[0])
        assertEquals(Row("Why", "\"push host not allowed\""), c.rows[1])
        assertEquals("Allow this push host in approval.push.allowedPushHosts on the server.", c.footer)
    }

    @Test
    fun unreachedIsNotSetUpAndRetriesOnOpen() {
        val c = card(android.copy(status = PushRouteStatus.Unreached("this pairing needs to be renewed first")))
        assertEquals(Row("State", "Not set up", Tone.WARN), c.rows[0])
        assertEquals(Row("Why", "this pairing needs to be renewed first"), c.rows[1])
        assertEquals("Tries again when the app opens.", c.footer)
    }

    @Test
    fun unreachedWhyStopsBeforeTheTechnicalDetail() {
        val expected = mapOf(
            "cannot reach the server: timeout" to "cannot reach the server",
            "trust check failed: pin mismatch: leaf" to "trust check failed",
            "server error 500" to "server error 500",
        )
        for ((why, shown) in expected) {
            val c = card(android.copy(status = PushRouteStatus.Unreached(why)))
            assertEquals(listOf(Row("State", "Not set up", Tone.WARN), Row("Why", shown)), c.rows.take(2), why)
            assertEquals("Tries again when the app opens.", c.footer)
        }
    }

    @Test
    fun aSingleUnreachedDeploymentIsNotSetUp() {
        for (paired in listOf(0, 1)) {
            val c = card(ios.copy(status = offline, pairedCount = paired))
            assertEquals(
                listOf(Row("State", "Not set up", Tone.WARN), Row("Why", "cannot reach the server")),
                c.rows,
                "paired $paired",
            )
            assertEquals("Tries again when the app opens.", c.footer)
            assertNull(c.deployments)
        }
    }

    @Test
    fun anUnreachedOpenDeploymentIsOnWhileAnotherTookTheRoute() {
        val c = card(ios.copy(status = offline, pairedCount = 3))
        assertEquals(listOf(Row("State", "On", Tone.GOOD), Row("Through", "Apple push")), c.rows)
        assertNull(c.footer)
        assertEquals(PushCard.Deployments(3, listOf(PushCard.Deployments.Item(alpha, isOpen = true))), c.deployments)
    }

    @Test
    fun anUnreachedOpenDeploymentIsNotSetUpWhenNoOtherTookTheRoute() {
        val c = card(ios.copy(status = offline, pairedCount = 2, notReached = listOf(bravo)))
        assertEquals(
            listOf(Row("State", "Not set up", Tone.WARN), Row("Why", "cannot reach the server")),
            c.rows,
        )
        assertEquals("Tries again when the app opens.", c.footer)
        assertEquals(
            PushCard.Deployments(
                2,
                listOf(PushCard.Deployments.Item(alpha, isOpen = true), PushCard.Deployments.Item(bravo)),
            ),
            c.deployments,
        )
    }

    @Test
    fun aRefusedOpenDeploymentKeepsItsOwnRowsAmongSeveral() {
        val c = card(ios.copy(status = PushRouteStatus.Rejected(apns, "push host not allowed"), pairedCount = 3))
        assertEquals(Row("State", "Refused by the server", Tone.BAD), c.rows[0])
        assertEquals(PushCard.Deployments(3, emptyList()), c.deployments)
    }

    @Test
    fun unavailablePointsAtUnifiedPush() {
        val why = PushPrefs.NO_FIREBASE_CONFIG_TEXT
        val c = card(android.copy(status = PushRouteStatus.Unavailable(why)))
        assertEquals(Row("State", "Cannot reach this phone", Tone.BAD), c.rows[0])
        assertEquals(Row("Why", why), c.rows[1])
        assertEquals("Pick UnifiedPush above to get alerts in the background.", c.footer)
    }

    @Test
    fun noRouteWithPollingPickedIsOffPolling() {
        val c = card(android.copy(effective = PushTransport.POLL_ONLY))
        assertEquals(listOf(Row("State", "Off, polling")), c.rows)
        assertEquals("The app checks for requests only while it is open.", c.footer)
    }

    @Test
    fun noRouteAndNoTokenFromIosSaysWhy() {
        val c = card(ios.copy(tokenFailure = "no valid aps-environment"))
        assertEquals(
            listOf(
                Row("State", "Not set up", Tone.WARN),
                Row("Why", "iOS gave no push token (no valid aps-environment)"),
            ),
            c.rows,
        )
        assertEquals("Tries again by itself.", c.footer)
    }

    @Test
    fun noRouteYetIsSettingUp() {
        val c = card(ios)
        assertEquals(listOf(Row("State", "Setting up")), c.rows)
        assertNull(c.footer)
        assertNull(c.deployments)
    }

    @Test
    fun setUpShowsOnlyForARegisteredRouteWithAKnownTime() {
        val registered = ios.copy(status = PushRouteStatus.Registered(apns), lastRegisteredEpochSeconds = now - 180)
        assertEquals(Row("Set up", "3m ago"), card(registered).rows[2])
        assertEquals(listOf("State", "Through"), card(registered.copy(lastRegisteredEpochSeconds = null)).rows.map { it.label })
        val unreached = registered.copy(status = PushRouteStatus.Unreached("server error 500"))
        assertEquals(listOf("State", "Why"), card(unreached).rows.map { it.label })
    }

    @Test
    fun lastAlertShowsOnlyWhereDeliveriesAreTracked() {
        val registered = android.copy(status = PushRouteStatus.Registered(apns))
        assertEquals(Row("Last alert", "none yet"), card(registered).rows.last())
        assertEquals(Row("Last alert", "2m ago"), card(registered.copy(lastDeliveryEpochSeconds = now - 120)).rows.last())
        assertEquals(listOf("State", "Through"), card(registered.copy(tracksDeliveries = false)).rows.map { it.label })
    }

    @Test
    fun focusWarnsWhenTimeSensitiveAlertsAreOff() {
        val c = card(ios.copy(status = PushRouteStatus.Registered(apns), focusMayHold = true))
        assertEquals(Row("Focus", "Time-sensitive alerts are off", Tone.WARN), c.rows.last())
    }

    @Test
    fun rowsKeepOneOrder() {
        val c = card(
            android.copy(
                status = PushRouteStatus.Registered(apns),
                lastRegisteredEpochSeconds = now, lastDeliveryEpochSeconds = now, focusMayHold = true,
            ),
        )
        assertEquals(listOf("State", "Through", "Set up", "Last alert", "Focus"), c.rows.map { it.label })
    }

    @Test
    fun deploymentsCountShowsFromTwoPairedAndCarriesTheUnreached() {
        val missed = listOf(DeploymentSummary("b", "Bravo"), DeploymentSummary("c", "Charlie"))
        val registered = ios.copy(status = PushRouteStatus.Registered(apns))
        assertNull(card(registered.copy(pairedCount = 1)).deployments)
        assertEquals(PushCard.Deployments(2, emptyList()), card(registered.copy(pairedCount = 2)).deployments)
        assertEquals(
            PushCard.Deployments(7, missed.map { PushCard.Deployments.Item(it) }),
            card(registered.copy(pairedCount = 7, notReached = missed)).deployments,
        )
        // An unreached open deployment is counted too and listed first.
        val unreached = registered.copy(status = PushRouteStatus.Unreached("server error 500"), pairedCount = 7, notReached = missed)
        assertEquals(
            PushCard.Deployments(
                7,
                listOf(PushCard.Deployments.Item(alpha, isOpen = true)) + missed.map { PushCard.Deployments.Item(it) },
            ),
            card(unreached).deployments,
        )
    }
}
