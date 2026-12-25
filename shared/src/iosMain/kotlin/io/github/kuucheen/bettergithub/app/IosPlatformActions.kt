package io.github.kuucheen.bettergithub.app

import io.github.kuucheen.bettergithub.core.data.present
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication

internal class IosPlatformActions : PlatformActions {
    override fun openInBrowser(url: String) {
        val address = NSURL.URLWithString(url) ?: return
        when (address.scheme?.lowercase()) {
            "https", "http" -> present(SFSafariViewController(uRL = address))
            // Links written by others have no business on this device, or in this app itself.
            "file", APP_SCHEME, null -> Unit
            else -> UIApplication.sharedApplication.openURL(address, emptyMap<Any?, Any>(), completionHandler = null)
        }
    }

    override fun share(url: String) {
        val address = NSURL.URLWithString(url) ?: return
        present(UIActivityViewController(listOf(address), null))
    }
}
