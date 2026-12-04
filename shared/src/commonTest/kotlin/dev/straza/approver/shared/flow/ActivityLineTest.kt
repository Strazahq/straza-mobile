package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ResolvedRequest
import dev.straza.approver.shared.net.ResolvedState
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1789000000L
private const val THIS = "apd_this"

class ActivityLineTest {

    private fun row(
        state: ResolvedState = ResolvedState.APPROVED,
        decidedBy: String? = null,
        surface: String? = null,
        deviceId: String? = null,
        isTicket: Boolean = false,
        grantExpiresAt: Long? = null,
        consumedAt: Long? = null,
    ) = ResolvedRequest(
        id = "apr_1", requester = "nova", toolLabel = "aws:op", ruleId = "r",
        state = state, decidedBy = decidedBy, decidedAtEpochSeconds = NOW - 60,
        isTicket = isTicket,
        grantExpiresAtEpochSeconds = grantExpiresAt, consumedAtEpochSeconds = consumedAt,
        decidedViaSurface = surface, decidedViaDeviceId = deviceId,
    )

    private fun text(r: ResolvedRequest) = ActivityLine.text(r, ActivityOutcome.of(r, NOW), NOW, THIS)

    @Test
    fun `every outcome has a mark`() {
        val expected = mapOf(
            ActivityOutcome.APPROVED to ActivityMark.OK,
            ActivityOutcome.USED to ActivityMark.OK,
            ActivityOutcome.GRANT_ACTIVE to ActivityMark.OK,
            ActivityOutcome.RAN_ONCE to ActivityMark.OK,
            ActivityOutcome.RUN_PENDING to ActivityMark.OK,
            ActivityOutcome.DENIED to ActivityMark.NO,
            ActivityOutcome.UNUSED to ActivityMark.IDLE,
            ActivityOutcome.NOT_RUN to ActivityMark.IDLE,
            ActivityOutcome.EXPIRED to ActivityMark.IDLE,
            ActivityOutcome.UNKNOWN to ActivityMark.IDLE,
        )
        assertEquals(ActivityOutcome.entries.toSet(), expected.keys)
        expected.forEach { (outcome, mark) -> assertEquals(mark, ActivityLine.mark(outcome), outcome.name) }
    }

    @Test
    fun `a hold that ran`() = assertEquals(
        "Approved by kim via Slack · ran once",
        text(row(decidedBy = "kim", surface = "slack", grantExpiresAt = NOW - 10, consumedAt = NOW - 50)),
    )

    @Test
    fun `a hold this phone approved that can still run`() = assertEquals(
        "Approved by you on this phone · not run yet",
        text(row(decidedBy = "me", surface = "phone", deviceId = THIS, grantExpiresAt = NOW + 40)),
    )

    @Test
    fun `a hold whose window closed without a run`() = assertEquals(
        "Approved by you on this phone · not run",
        text(row(decidedBy = "me", surface = "phone", deviceId = THIS, grantExpiresAt = NOW - 1)),
    )

    @Test
    fun `a ticket that was used`() = assertEquals(
        "Approved by sam in the console · used",
        text(row(decidedBy = "sam", surface = "console", isTicket = true, grantExpiresAt = NOW + 600, consumedAt = NOW - 30)),
    )

    @Test
    fun `a ticket that can still be used names the time left`() = assertEquals(
        "Approved by you on this phone · usable for 40\u00A0min",
        text(row(decidedBy = "me", surface = "phone", deviceId = THIS, isTicket = true, grantExpiresAt = NOW + 2400)),
    )

    @Test
    fun `the usable span is days then hours then minutes with a floor of one`() {
        fun usable(seconds: Long) = text(row(decidedBy = "kim", surface = "slack", isTicket = true, grantExpiresAt = NOW + seconds))
        assertEquals("Approved by kim via Slack · usable for 2\u00A0d", usable(2 * 86_400 + 5))
        assertEquals("Approved by kim via Slack · usable for 3\u00A0h", usable(3 * 3600 + 59))
        assertEquals("Approved by kim via Slack · usable for 1\u00A0min", usable(20))
    }

    @Test
    fun `an active grant without an expiry is plainly usable`() = assertEquals(
        "Approved by kim via Slack · usable",
        ActivityLine.text(row(decidedBy = "kim", surface = "slack", isTicket = true), ActivityOutcome.GRANT_ACTIVE, NOW, THIS),
    )

    @Test
    fun `a ticket that was never used`() = assertEquals(
        "Approved by dana from a browser · not used",
        text(row(decidedBy = "dana", surface = "browser", isTicket = true, grantExpiresAt = NOW - 3600)),
    )

    @Test
    fun `an approval with no use window has no tail`() = assertEquals(
        "Approved by kim from their phone",
        text(row(decidedBy = "kim", surface = "phone", deviceId = "apd_other")),
    )

    @Test
    fun `a denial`() = assertEquals(
        "Denied by dana from a browser",
        text(row(state = ResolvedState.DENIED, decidedBy = "dana", surface = "browser")),
    )

    @Test
    fun `nobody decided in time`() = assertEquals(
        "Expired · nobody decided, so it was denied",
        text(row(state = ResolvedState.EXPIRED)),
    )

    @Test
    fun `the server names nobody`() = assertEquals(
        "Approved · ran once",
        text(row(consumedAt = NOW - 5)),
    )

    @Test
    fun `a state this build does not know`() =
        assertEquals("Resolved", text(row(state = ResolvedState.UNKNOWN, decidedBy = "kim", surface = "slack")))

    @Test
    fun `this phone signed it even when the server sends no name`() = assertEquals(
        "Denied by you on this phone",
        text(row(state = ResolvedState.DENIED, surface = "phone", deviceId = THIS)),
    )

    @Test
    fun `a phone row without a device id is never this phone`() {
        assertEquals("Approved by kim from their phone", text(row(decidedBy = "kim", surface = "phone")))
        assertEquals(
            "Approved by kim from their phone",
            ActivityLine.text(row(decidedBy = "kim", surface = "phone"), ActivityOutcome.APPROVED, NOW, null),
        )
    }

    @Test
    fun `a legacy api or unknown surface reads as an enrolled device`() {
        assertEquals("Approved by kim from an enrolled device", text(row(decidedBy = "kim", surface = "api")))
        assertEquals("Approved by kim from an enrolled device", text(row(decidedBy = "kim", surface = "hologram", deviceId = THIS)))
    }

    @Test
    fun `a name without a surface and a surface without a name`() {
        assertEquals("Approved by kim", text(row(decidedBy = "kim")))
        assertEquals("Denied", text(row(state = ResolvedState.DENIED, surface = "slack")))
    }
}
