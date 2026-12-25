package io.github.kuucheen.bettergithub

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import io.github.kuucheen.bettergithub.app.PlatformActions

internal class AndroidPlatformActions(private val context: Context) : PlatformActions {
    override fun openInBrowser(url: String) {
        val uri = Uri.parse(url).normalizeScheme()
        try {
            when (uri.scheme) {
                "https", "http" -> {
                    val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
                    tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    // This app can be the default for github.com links, and must not open itself again.
                    tab.intent.setPackage(browserPackage() ?: return)
                    tab.launchUrl(context, uri)
                }
                // Android ends apps that pass on files, and links written by others have no business on this device.
                "file", "content", null -> Unit
                else -> context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (_: ActivityNotFoundException) {
            // There is no app that could open the link.
        } catch (_: SecurityException) {
            // The app that could open the link doesn't want to be opened by others.
        }
    }

    override fun share(url: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun browserPackage(): String? {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val packages = context.packageManager
        val default = packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        // Without a default browser the system answers with its own chooser, which isn't a browser.
        val browsers = packages.queryIntentActivities(intent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        return default?.takeIf { it in browsers } ?: browsers.firstOrNull { it != context.packageName }
    }
}
