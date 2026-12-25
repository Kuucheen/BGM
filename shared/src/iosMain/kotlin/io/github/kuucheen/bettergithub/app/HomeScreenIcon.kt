package io.github.kuucheen.bettergithub.app

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UIKit.UIApplication
import platform.UIKit.alternateIconName
import platform.UIKit.setAlternateIconName

/** Changes the icon on the home screen when another one is chosen. iOS remembers the icon and tells the user about every change. */
internal suspend fun followAppIcon(settings: AppSettings) {
    settings.appIcon.value = shownIcon().name
    settings.appIcon.flow.collect { name ->
        val icon = AppIcon.named(name)
        if (icon != shownIcon() && !show(icon)) settings.appIcon.value = shownIcon().name
    }
}

private fun shownIcon(): AppIcon {
    val shown = UIApplication.sharedApplication.alternateIconName
    return AppIcon.entries.firstOrNull { it.assetName == shown } ?: AppIcon.Default
}

private suspend fun show(icon: AppIcon): Boolean = suspendCancellableCoroutine { continuation ->
    UIApplication.sharedApplication.setAlternateIconName(icon.assetName) { error -> continuation.resume(error == null) }
}

/** The name in `Assets.xcassets`. The default icon has none. */
private val AppIcon.assetName get() = if (this == AppIcon.Default) null else "AppIcon-$name"
