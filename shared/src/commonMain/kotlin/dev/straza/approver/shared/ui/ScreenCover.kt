package dev.straza.approver.shared.ui

/** ScreenCover is what hides the app's window from the app switcher and from screen capture. */
sealed interface ScreenCover {

    /** None leaves the app uncovered. */
    data object None : ScreenCover

    /** Plain is an opaque cover with nothing on it. */
    data object Plain : ScreenCover

    /** Captured is the cover shown while the screen is recorded or mirrored, with the sentence that explains it. */
    data object Captured : ScreenCover {
        val title = "Screen recording is on"
        val body = "Straza hides requests while the screen is recorded or mirrored. " +
            "Stop the recording or the mirroring to continue."
    }
}

/**
 * screenCover decides what covers the app. Capture covers the whole app in
 * every state, and the background is always covered. An inactive app is
 * covered unless a signature is in flight: Face ID makes the app inactive
 * while its sheet is up, and a cover then would hide the request the person
 * is confirming.
 */
fun screenCover(active: Boolean, inBackground: Boolean, captured: Boolean, signing: Boolean): ScreenCover = when {
    captured -> ScreenCover.Captured
    inBackground -> ScreenCover.Plain
    !active && !signing -> ScreenCover.Plain
    else -> ScreenCover.None
}
