package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ResolvedState
import dev.straza.approver.shared.protocol.Verdict

/** UnconfirmedNotice is the notice [text] to show, or null for none, and whether the request stays open. */
data class UnconfirmedNotice(val text: String?, val keepOpen: Boolean)

/**
 * UnconfirmedDecision settles a decision that drew no answer from what the
 * server says afterwards: one pending fetch and, when the request has left
 * that list, the first history page.
 */
object UnconfirmedDecision {

    /** needsHistory is true when [pending] was fetched and no longer lists [requestId]. */
    fun needsHistory(requestId: String, pending: ApprovalScreen): Boolean =
        pending is ApprovalScreen.Pending && pending.requests.none { it.id == requestId }

    /**
     * notice picks what to show after a [verdict] on [requestId] drew no
     * answer, from the fetches made afterwards. [history] is null when it was
     * not fetched, which [needsHistory] decides.
     */
    fun notice(
        requestId: String,
        verdict: Verdict,
        pending: ApprovalScreen,
        history: ActivityScreen?,
        thisDeviceId: String?,
    ): UnconfirmedNotice = when (pending) {
        is ApprovalScreen.Pending ->
            if (pending.requests.any { it.id == requestId }) {
                UnconfirmedNotice(STILL_WAITING, keepOpen = true)
            } else {
                UnconfirmedNotice(ended(requestId, verdict, history, thisDeviceId), keepOpen = false)
            }
        is ApprovalScreen.CannotReach, is ApprovalScreen.Untrusted -> UnconfirmedNotice(NOT_KNOWN, keepOpen = false)
        // Each of these screens says what to do next, and nothing can be
        // decided from it. A pending fetch never returns Loading or NotEnrolled.
        ApprovalScreen.Revoked, ApprovalScreen.RenewNeeded, is ApprovalScreen.UpdateRequired,
        is ApprovalScreen.Suspended, ApprovalScreen.Loading, ApprovalScreen.NotEnrolled,
        -> UnconfirmedNotice(null, keepOpen = false)
    }

    private fun ended(requestId: String, verdict: Verdict, history: ActivityScreen?, thisDeviceId: String?): String {
        val row = (history as? ActivityScreen.Resolved)?.items?.firstOrNull { it.id == requestId }
            ?: return NO_LONGER_WAITING
        val sent = if (verdict == Verdict.APPROVE) ResolvedState.APPROVED else ResolvedState.DENIED
        return if (row.state == sent && DecidedAttribution.byThisPhone(row.decidedViaSurface, row.decidedViaDeviceId, thisDeviceId)) {
            "The answer was lost on the way back, but the server has your decision: ${sent.wire}."
        } else {
            "Already resolved elsewhere: ${row.state.wire}"
        }
    }

    private const val STILL_WAITING =
        "Could not submit: the server did not answer, and the request is still waiting. Try again."

    private const val NO_LONGER_WAITING =
        "The server did not answer, and the request is no longer waiting. Open Activity to see how it ended."

    private const val NOT_KNOWN =
        "Could not submit: the server could not be reached, so it is not known whether your decision " +
            "was recorded. Open Activity when the connection is back."
}
