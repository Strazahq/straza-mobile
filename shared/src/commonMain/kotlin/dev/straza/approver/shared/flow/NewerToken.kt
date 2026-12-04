package dev.straza.approver.shared.flow

import dev.straza.approver.shared.security.Enrollment

/**
 * newerStoredToken returns [stored] when it is the same pairing as [sent], by
 * approver device id, with a different token, else null. The server ends a
 * token once its device gets a newer one, so a call can fail on a token the
 * app already replaced.
 */
fun newerStoredToken(sent: Enrollment, stored: Enrollment?): Enrollment? =
    stored?.takeIf { it.approverDeviceId == sent.approverDeviceId && it.deviceToken != sent.deviceToken }
