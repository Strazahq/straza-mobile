package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.PendingRequest
import dev.straza.approver.shared.net.ResolvedRequest
import dev.straza.approver.shared.net.ResolvedState
import dev.straza.approver.shared.protocol.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnconfirmedDecisionTest {

    private val me = "apd_me"

    private fun pending(id: String) = PendingRequest(
        id = id,
        requester = "nova",
        toolLabel = "midpoint:disable_user",
        ruleId = "disable-user-needs-human",
        justification = "offboarding",
        challenge = "nonce-$id",
    )

    private fun resolved(
        id: String,
        state: ResolvedState,
        surface: String? = "phone",
        deviceId: String? = me,
    ) = ResolvedRequest(
        id = id,
        requester = "nova",
        toolLabel = "midpoint:disable_user",
        ruleId = "disable-user-needs-human",
        state = state,
        decidedBy = if (state == ResolvedState.EXPIRED) null else "kim",
        decidedAtEpochSeconds = 1_789_000_000L,
        decidedViaSurface = surface,
        decidedViaDeviceId = deviceId,
    )

    private val listWithout = ApprovalScreen.Pending(listOf(pending("apr_2")))

    private fun history(vararg rows: ResolvedRequest) = ActivityScreen.Resolved(rows.toList())

    private fun notice(
        verdict: Verdict = Verdict.APPROVE,
        pending: ApprovalScreen = listWithout,
        history: ActivityScreen? = null,
    ) = UnconfirmedDecision.notice("apr_1", verdict, pending, history, me)

    @Test
    fun `a request still in the list stays open and can be tried again`() {
        val got = notice(pending = ApprovalScreen.Pending(listOf(pending("apr_2"), pending("apr_1"))))
        assertEquals(
            UnconfirmedNotice(
                "Could not submit: the server did not answer, and the request is still waiting. Try again.",
                keepOpen = true,
            ),
            got,
        )
    }

    @Test
    fun `this phone's decision with the verdict sent says the server has it`() {
        assertEquals(
            UnconfirmedNotice(
                "The answer was lost on the way back, but the server has your decision: approved.",
                keepOpen = false,
            ),
            notice(history = history(resolved("apr_9", ResolvedState.DENIED), resolved("apr_1", ResolvedState.APPROVED))),
        )
        assertEquals(
            UnconfirmedNotice(
                "The answer was lost on the way back, but the server has your decision: denied.",
                keepOpen = false,
            ),
            notice(Verdict.DENY, history = history(resolved("apr_1", ResolvedState.DENIED))),
        )
    }

    @Test
    fun `another decider reads as resolved elsewhere`() {
        val byBrowser = resolved("apr_1", ResolvedState.DENIED, surface = "browser", deviceId = null)
        assertEquals(
            UnconfirmedNotice("Already resolved elsewhere: denied", keepOpen = false),
            notice(history = history(byBrowser)),
        )
    }

    @Test
    fun `this phone with the other verdict reads as resolved elsewhere`() {
        assertEquals(
            UnconfirmedNotice("Already resolved elsewhere: denied", keepOpen = false),
            notice(history = history(resolved("apr_1", ResolvedState.DENIED))),
        )
    }

    @Test
    fun `another device with the same state reads as resolved elsewhere`() {
        val theirPhone = resolved("apr_1", ResolvedState.APPROVED, deviceId = "apd_other")
        assertEquals(
            UnconfirmedNotice("Already resolved elsewhere: approved", keepOpen = false),
            notice(history = history(theirPhone)),
        )
    }

    @Test
    fun `an expired row in history reads as resolved elsewhere`() {
        val expired = resolved("apr_1", ResolvedState.EXPIRED, surface = null, deviceId = null)
        assertEquals(
            UnconfirmedNotice("Already resolved elsewhere: expired", keepOpen = false),
            notice(history = history(expired)),
        )
    }

    @Test
    fun `a request gone from the list and from the first history page points to Activity`() {
        assertEquals(
            UnconfirmedNotice(
                "The server did not answer, and the request is no longer waiting. Open Activity to see how it ended.",
                keepOpen = false,
            ),
            notice(history = history(resolved("apr_9", ResolvedState.APPROVED))),
        )
    }

    @Test
    fun `a request gone from the list with a failed history fetch points to Activity`() {
        val expected = UnconfirmedNotice(
            "The server did not answer, and the request is no longer waiting. Open Activity to see how it ended.",
            keepOpen = false,
        )
        assertEquals(expected, notice(history = ActivityScreen.CannotReach("timeout")))
        assertEquals(expected, notice(history = ActivityScreen.Untrusted("PinMismatchException")))
        assertEquals(expected, notice(history = null))
    }

    @Test
    fun `a failed pending fetch says it is not known whether the decision counted`() {
        val expected = UnconfirmedNotice(
            "Could not submit: the server could not be reached, so it is not known whether your decision " +
                "was recorded. Open Activity when the connection is back.",
            keepOpen = false,
        )
        assertEquals(expected, notice(pending = ApprovalScreen.CannotReach("timeout")))
        assertEquals(expected, notice(pending = ApprovalScreen.CannotReach("server error 500")))
        assertEquals(expected, notice(pending = ApprovalScreen.Untrusted("PinMismatchException")))
    }

    @Test
    fun `revocation renewal and an outdated app keep their own screens with no notice`() {
        for (screen in listOf(ApprovalScreen.Revoked, ApprovalScreen.RenewNeeded, ApprovalScreen.UpdateRequired(29))) {
            assertEquals(UnconfirmedNotice(null, keepOpen = false), notice(pending = screen), screen.toString())
        }
    }

    @Test
    fun `history is asked only when the pending fetch succeeded without the request`() {
        assertTrue(UnconfirmedDecision.needsHistory("apr_1", listWithout))
        assertTrue(UnconfirmedDecision.needsHistory("apr_1", ApprovalScreen.Pending(emptyList())))
        assertFalse(UnconfirmedDecision.needsHistory("apr_1", ApprovalScreen.Pending(listOf(pending("apr_1")))))
        assertFalse(UnconfirmedDecision.needsHistory("apr_1", ApprovalScreen.CannotReach("timeout")))
        assertFalse(UnconfirmedDecision.needsHistory("apr_1", ApprovalScreen.RenewNeeded))
    }
}
