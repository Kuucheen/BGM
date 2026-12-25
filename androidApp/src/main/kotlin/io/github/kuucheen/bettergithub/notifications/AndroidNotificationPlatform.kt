package io.github.kuucheen.bettergithub.notifications

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPermission
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Connects the shared part of the notifications with Android's permission, settings and scheduled work. */
internal class AndroidNotificationPlatform(
    private val application: Application,
    private val notifications: SystemNotifications,
    private val preferences: NotificationPreferences,
    private val accounts: AccountManager,
    settings: AppSettings,
) : NotificationPlatform, Application.ActivityLifecycleCallbacks {
    private val hasAsked = settings.boolean("notifications_permission_asked", false)
    private var activity: Activity? = null

    private val _permission = MutableStateFlow(currentPermission())
    override val permission: StateFlow<NotificationPermission> = _permission.asStateFlow()

    /** Keeps everything up to date for as long as the app runs. */
    fun start(scope: CoroutineScope) {
        notifications.createChannels()
        application.registerActivityLifecycleCallbacks(this)
        scope.launch {
            accounts.state.map { state -> state.accounts.mapTo(HashSet()) { it.id } }.distinctUntilChanged().collect {
                notifications.keepOnly(it)
                updateSchedule()
            }
        }
    }

    override fun requestPermission() {
        val current = activity
        when {
            notifications.areAllowed -> Unit
            // Android only shows its dialog until the user has declined it twice.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && current != null &&
                (!hasAsked.value || current.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) -> {
                hasAsked.value = true
                current.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
            }
            else -> openSystemSettings()
        }
    }

    override fun openSystemSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, application.packageName)
        application.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun updateSchedule() {
        if (preferences.enabled.value && accounts.state.value.accounts.isNotEmpty()) {
            NotificationWorker.schedule(application, preferences.intervalMinutes.value)
        } else {
            NotificationWorker.cancel(application)
        }
    }

    override fun dismiss(threadIds: Collection<String>) = notifications.dismiss(threadIds)

    private fun currentPermission() = when {
        notifications.areAllowed -> NotificationPermission.Granted
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasAsked.value -> NotificationPermission.NotAsked
        else -> NotificationPermission.Denied
    }

    /** The permission can only change while another window is in front, such as the dialog or the system settings. */
    override fun onActivityResumed(activity: Activity) {
        this.activity = activity
        _permission.value = currentPermission()
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (this.activity == activity) this.activity = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
