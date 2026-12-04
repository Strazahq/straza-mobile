package dev.straza.approver.shared.flow

import dev.straza.approver.shared.net.ResolvedRequest

/** ActivityMark is the round mark at the start of an Activity row. */
enum class ActivityMark { OK, NO, IDLE }

/** ActivityLine words the one line under an Activity row's title: who decided and what happened after. */
object ActivityLine {

    fun mark(outcome: ActivityOutcome): ActivityMark = when (outcome) {
        ActivityOutcome.APPROVED, ActivityOutcome.USED, ActivityOutcome.GRANT_ACTIVE,
        ActivityOutcome.RAN_ONCE, ActivityOutcome.RUN_PENDING -> ActivityMark.OK
        ActivityOutcome.DENIED -> ActivityMark.NO
        ActivityOutcome.UNUSED, ActivityOutcome.NOT_RUN, ActivityOutcome.EXPIRED, ActivityOutcome.UNKNOWN -> ActivityMark.IDLE
    }

    fun text(item: ResolvedRequest, outcome: ActivityOutcome, nowEpochSeconds: Long, thisDeviceId: String?): String {
        when (outcome) {
            ActivityOutcome.EXPIRED -> return "Expired · nobody decided, so it was denied"
            ActivityOutcome.UNKNOWN -> return "Resolved"
            else -> Unit
        }
        val head = listOfNotNull(
            if (outcome == ActivityOutcome.DENIED) "Denied" else "Approved",
            DecidedAttribution.decider(item.decidedBy, item.decidedViaSurface, item.decidedViaDeviceId, thisDeviceId),
        ).joinToString(" ")
        val tail = when (outcome) {
            ActivityOutcome.RAN_ONCE -> "ran once"
            ActivityOutcome.RUN_PENDING -> "not run yet"
            ActivityOutcome.NOT_RUN -> "not run"
            ActivityOutcome.USED -> "used"
            ActivityOutcome.UNUSED -> "not used"
            ActivityOutcome.GRANT_ACTIVE ->
                Expiry.compactLabel(item.grantExpiresAtEpochSeconds, nowEpochSeconds, isTicket = true)
                    ?.takeIf { !Expiry.isExpired(item.grantExpiresAtEpochSeconds, nowEpochSeconds) }
                    // A no-break space keeps the number and its unit on one line.
                    ?.let { "usable for ${it.replace(' ', '\u00A0')}" } ?: "usable"
            else -> null
        }
        return if (tail == null) head else "$head · $tail"
    }
}
