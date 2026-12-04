@file:OptIn(ExperimentalForeignApi::class)

package dev.straza.approver.shared.host

import dev.straza.approver.shared.ui.ScreenCover
import dev.straza.approver.shared.ui.screenCover
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIAccessibilityPostNotification
import platform.UIKit.UIAccessibilityScreenChangedNotification
import platform.UIKit.UIAccessibilityTraitHeader
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState.UIApplicationStateActive
import platform.UIKit.UIApplicationState.UIApplicationStateBackground
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIFontMetrics
import platform.UIKit.UIFontTextStyleBody
import platform.UIKit.UIFontTextStyleTitle2
import platform.UIKit.UIFontWeightSemibold
import platform.UIKit.UILabel
import platform.UIKit.UILayoutConstraintAxisVertical
import platform.UIKit.UIScreenCapturedDidChangeNotification
import platform.UIKit.UIStackView
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIWindow
import platform.UIKit.accessibilityElementsHidden
import platform.UIKit.accessibilityTraits
import platform.UIKit.accessibilityViewIsModal

/**
 * IosScreenCover puts an opaque UIKit view over the whole window when
 * [screenCover] asks for one. It updates synchronously in the lifecycle and
 * capture notifications on main, because iOS takes the app switcher snapshot
 * before Compose would draw another frame.
 *
 * @param window the window to cover, or null before the app has one.
 * @param signing whether a signature is in flight, read on main.
 */
internal class IosScreenCover(
    private val window: () -> UIWindow?,
    private val signing: () -> Boolean,
) {
    private var active = UIApplication.sharedApplication.applicationState == UIApplicationStateActive
    private var inBackground = UIApplication.sharedApplication.applicationState == UIApplicationStateBackground
    private var shown: ScreenCover = ScreenCover.None
    private var cover: CoverView? = null

    init {
        observe(UIApplicationWillResignActiveNotification) { active = false }
        observe(UIApplicationDidEnterBackgroundNotification) { inBackground = true }
        observe(UIApplicationWillEnterForegroundNotification) { inBackground = false }
        observe(UIApplicationDidBecomeActiveNotification) {
            active = true
            inBackground = false
        }
        observe(UIScreenCapturedDidChangeNotification) {}
    }

    private fun observe(name: String?, change: () -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { _ ->
            change()
            update()
        }
    }

    private fun update() {
        val host = window() ?: return
        // UIScreen.isCaptured covers recording, AirPlay and cabled mirroring
        // on every supported iOS; the scene capture trait needs iOS 17.
        val captured = host.windowScene?.screen?.captured ?: false
        val next = screenCover(active = active, inBackground = inBackground, captured = captured, signing = signing())
        val wasCaptured = shown == ScreenCover.Captured
        shown = next
        if (next == ScreenCover.None) {
            cover?.removeFromSuperview()
        } else {
            val view = cover ?: CoverView().also { cover = it }
            view.showNotice(next == ScreenCover.Captured)
            if (view.superview != host) {
                view.setFrame(host.bounds)
                host.addSubview(view)
            } else {
                host.bringSubviewToFront(view)
            }
        }
        // The plain cover stays out of VoiceOver, so focus survives the app
        // switcher. The capture notice takes focus and hands it back.
        if (next == ScreenCover.Captured && !wasCaptured) {
            UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, cover?.title)
        } else if (next != ScreenCover.Captured && wasCaptured) {
            UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, null)
        }
    }
}

/** CoverView is the opaque cover in the app's dark background colour. Its notice shows only under capture. */
private class CoverView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    val title = label(
        ScreenCover.Captured.title,
        UIFontMetrics.metricsForTextStyle(UIFontTextStyleTitle2)
            .scaledFontForFont(UIFont.systemFontOfSize(22.0, weight = UIFontWeightSemibold)),
        rgb(0xE9EFF9),
    ).apply { accessibilityTraits = UIAccessibilityTraitHeader }
    private val body = label(
        ScreenCover.Captured.body,
        UIFont.preferredFontForTextStyle(UIFontTextStyleBody),
        rgb(0xAEBACD),
    )
    private val notice = UIStackView(arrangedSubviews = listOf(title, body))

    init {
        backgroundColor = rgb(0x070A11)
        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        notice.axis = UILayoutConstraintAxisVertical
        notice.spacing = 12.0
        notice.translatesAutoresizingMaskIntoConstraints = false
        addSubview(notice)
        NSLayoutConstraint.activateConstraints(
            listOf(
                notice.leadingAnchor.constraintEqualToAnchor(leadingAnchor, constant = 32.0),
                notice.trailingAnchor.constraintEqualToAnchor(trailingAnchor, constant = -32.0),
                notice.centerYAnchor.constraintEqualToAnchor(centerYAnchor),
            ),
        )
    }

    /** showNotice shows or hides the capture notice. Shown, the cover is modal for VoiceOver. */
    fun showNotice(show: Boolean) {
        notice.hidden = !show
        accessibilityElementsHidden = !show
        accessibilityViewIsModal = show
    }
}

private fun label(text: String, font: UIFont, color: UIColor) = UILabel().apply {
    this.text = text
    this.font = font
    textColor = color
    adjustsFontForContentSizeCategory = true
    numberOfLines = 0
    textAlignment = NSTextAlignmentCenter
}

private fun rgb(hex: Int) = UIColor(
    red = ((hex shr 16) and 0xFF) / 255.0,
    green = ((hex shr 8) and 0xFF) / 255.0,
    blue = (hex and 0xFF) / 255.0,
    alpha = 1.0,
)
