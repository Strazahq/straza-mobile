package dev.straza.approver.shared.ui

/**
 * keyCreationFailedMessage words the pairing screen's error when this phone
 * cannot create its signing key.
 *
 * [setUp] names what the platform's key needs, such as "Face ID or Touch ID".
 * Of [detail], the exception text, only a Security framework error code is
 * kept, at the end, for support.
 */
fun keyCreationFailedMessage(setUp: String, detail: String?): String {
    val code = cfErrorCode(detail)
    return "This phone could not create its signing key. Check that $setUp is set up, then try again." +
        (code?.let { " (code $it)" } ?: "")
}

/**
 * signFailedNotice words the notice when this phone's key gave no signature.
 *
 * [nothingDone] says what did not happen, such as "Nothing was submitted". A
 * [biometryLocked] phone gets the way to lift the lock instead. Otherwise the
 * Security framework error code in [detail] is kept, because a cancelled
 * prompt and a key that can no longer sign both end here, and the code is
 * the one trace of which it was.
 */
fun signFailedNotice(nothingDone: String, biometryLocked: Boolean, detail: String?): String {
    if (biometryLocked) {
        return "Face ID or Touch ID is locked after too many failed tries. " +
            "Lock your phone, unlock it with your passcode, then try again."
    }
    val code = cfErrorCode(detail)
    return "$nothingDone (not authenticated${code?.let { ", code $it" } ?: ""})."
}

private fun cfErrorCode(detail: String?): String? = detail?.let { CF_ERROR_CODE.find(it)?.groupValues?.get(1) }

private val CF_ERROR_CODE = Regex("""CFError code (-?\d+)""")
