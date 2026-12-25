package io.github.kuucheen.bettergithub.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

/** Shows [controller], such as a sheet of the system, on top of everything else. Has to be called on the main thread. */
@OptIn(ExperimentalForeignApi::class)
fun present(controller: UIViewController) {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val scene = scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive } ?: scenes.firstOrNull()
    val root = scene?.keyWindow?.rootViewController ?: return
    val top = generateSequence(root) { shown -> shown.presentedViewController?.takeUnless { it.isBeingDismissed() } }.last()
    // iPads show sheets next to something, and fail without knowing what that is.
    controller.popoverPresentationController?.let { popover ->
        popover.sourceView = top.view
        popover.sourceRect = top.view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
        popover.permittedArrowDirections = 0u
    }
    top.presentViewController(controller, animated = true, completion = null)
}
