package io.github.kuucheen.bettergithub

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StyleRes
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon

/**
 * The icon on the home screen. Android can't change the icon of an app, but it can turn launcher entries on and off. The manifest
 * has one for each [AppIcon], and all of them start [MainActivity].
 */
internal object LauncherIcon {
    private const val ENTRIES = "io.github.kuucheen.bettergithub.icon"

    fun current(context: Context): AppIcon = AppIcon.entries.firstOrNull { context.isEnabled(it) } ?: AppIcon.Default

    /** Whether launchers show [icon] and nothing else. An interrupted change leaves the entry of the icon before turned on as well. */
    fun isOnlyEntry(context: Context, icon: AppIcon) = AppIcon.entries.all { context.isEnabled(it) == (it == icon) }

    /** What launchers start when somebody taps on [icon]. */
    fun entry(context: Context, icon: AppIcon) = ComponentName(context.packageName, "$ENTRIES.${icon.name}")

    /**
     * Android closes what was started through an entry that is turned off, so people would lose their place in the app. Starting the
     * activity that is already open only hands it another intent, and because of `relinquishTaskIdentity` in the manifest it doesn't
     * belong to the entry anymore from then on.
     */
    fun prepareChange(activity: Activity) = activity.startActivity(Intent(activity, activity.javaClass))

    fun change(context: Context, icon: AppIcon) {
        // The new one comes first, so that the app is never without an icon.
        context.setEnabled(icon, true)
        (AppIcon.entries - icon).forEach { context.setEnabled(it, false) }
    }

    /** Android remembers this for the next start. Before Android 12 the start screen always looks as the manifest says. */
    fun changeStartScreen(activity: Activity, icon: AppIcon) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) activity.splashScreen.setSplashScreenTheme(icon.startingTheme)
    }

    private fun Context.isEnabled(icon: AppIcon) = when (packageManager.getComponentEnabledSetting(entry(this, icon))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.Default
        else -> false
    }

    private fun Context.setEnabled(icon: AppIcon, enabled: Boolean) {
        if (isEnabled(icon) == enabled) return
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        packageManager.setComponentEnabledSetting(entry(this, icon), state, PackageManager.DONT_KILL_APP)
    }

    @get:StyleRes
    private val AppIcon.startingTheme: Int
        get() = when (this) {
            AppIcon.Green -> R.style.Theme_BetterGitHub_Starting
            AppIcon.Indigo -> R.style.Theme_BetterGitHub_Starting_Indigo
            AppIcon.Purple -> R.style.Theme_BetterGitHub_Starting_Purple
            AppIcon.Blue -> R.style.Theme_BetterGitHub_Starting_Blue
            AppIcon.Pink -> R.style.Theme_BetterGitHub_Starting_Pink
            AppIcon.Red -> R.style.Theme_BetterGitHub_Starting_Red
            AppIcon.Orange -> R.style.Theme_BetterGitHub_Starting_Orange
            AppIcon.White -> R.style.Theme_BetterGitHub_Starting_White
        }
}
