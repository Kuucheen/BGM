package io.github.kuucheen.bettergithub.app.notifications

import io.github.kuucheen.bettergithub.app.widgets.WidgetRefresh
import io.github.kuucheen.bettergithub.app.widgets.WidgetSync
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.background.AlertActions
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationCheck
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
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNTextInputNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/** Connects the shared part of the notifications with the permission, settings and background time of iOS. */
internal class IosNotificationPlatform(
    private val check: NotificationCheck,
    private val actions: AlertActions,
    private val preferences: NotificationPreferences,
    private val accounts: AccountManager,
    private val widgets: WidgetRefresh,
    private val widgetSync: WidgetSync,
    private val scope: CoroutineScope,
    private val open: (url: String) -> Unit,
) : NotificationPlatform {
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private val alerts = SystemAlerts(center)
    private val background = BackgroundCheck(scope, ::checkInBackground)

    /** The system only keeps a weak reference to it. */
    private val responses = AlertResponses(::respond)

    private val _permission = MutableStateFlow(NotificationPermission.NotAsked)
    override val permission: StateFlow<NotificationPermission> = _permission.asStateFlow()

    /** Keeps everything up to date for as long as the app runs. */
    fun start() {
        center.delegate = responses
        alerts.registerActions()
        background.register()
        refreshPermission()
        // The permission can only change while something else is in front, such as the dialog or the system settings.
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) {
            refreshPermission()
        }
        // Widgets can be added at any time, and nobody tells the app.
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) {
            updateSchedule()
        }
        scope.launch {
            accounts.state.map { state -> state.accounts.mapTo(HashSet()) { it.id } }.distinctUntilChanged().collect {
                alerts.keepOnly(it)
                updateSchedule()
            }
        }
    }

    override fun requestPermission() = when (permission.value) {
        NotificationPermission.Granted -> Unit
        NotificationPermission.Denied -> openSystemSettings()
        NotificationPermission.NotAsked ->
            center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> refreshPermission() }
    }

    override fun openSystemSettings() {
        val address = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(address, emptyMap<Any?, Any>(), completionHandler = null)
    }

    override fun updateSchedule() {
        scope.launch {
            // iOS only keeps one request for an app, so notifications and widgets have to share it.
            val intervals = listOfNotNull(
                preferences.intervalMinutes.value.takeIf { preferences.enabled.value },
                WIDGET_MINUTES.takeIf { widgets.hasWidgets() },
            )
            if (intervals.isEmpty() || accounts.state.value.accounts.isEmpty()) background.cancel() else background.schedule(intervals.min())
        }
    }

    override fun dismiss(threadIds: Collection<String>) = alerts.dismiss(threadIds)

    private fun refreshPermission() = center.getNotificationSettingsWithCompletionHandler { settings ->
        _permission.value = when (settings?.authorizationStatus) {
            null, UNAuthorizationStatusNotDetermined -> NotificationPermission.NotAsked
            UNAuthorizationStatusDenied -> NotificationPermission.Denied
            else -> NotificationPermission.Granted
        }
    }

    private suspend fun checkInBackground() {
        // Every request is good for one check only.
        updateSchedule()
        val result = check.run()
        alerts.dismiss(result.outdated)
        // The latest comes last, because iOS puts that on top.
        result.alerts.sortedBy { it.updatedAt }.forEach(alerts::show)
        if (widgets.hasWidgets()) widgetSync.refresh()
    }

    private fun respond(response: UNNotificationResponse, onDone: () -> Unit) {
        val thread = AlertThread.of(response.notification)
        // The user may have signed out while the notification was still there.
        if (thread == null || accounts.state.value.accounts.none { it.id == thread.accountId }) return onDone()
        if (response.actionIdentifier == UNNotificationDefaultActionIdentifier) {
            if (accounts.state.value.activeId != thread.accountId) accounts.switchTo(thread.accountId)
            open(thread.url)
        }
        val reply = (response as? UNTextInputNotificationResponse)?.userText?.trim()
        scope.launch {
            try {
                when (response.actionIdentifier) {
                    UNNotificationDefaultActionIdentifier, AlertAction.Read.name -> actions.markRead(thread.accountId, thread.id)
                    AlertAction.Done.name -> actions.markDone(thread.accountId, thread.id)
                    AlertAction.Reply.name -> if (!reply.isNullOrEmpty()) reply(thread, reply)
                }
            } catch (_: GitHubException) {
                // The thread is still unread, so it waits in the inbox.
            }
            onDone()
        }
    }

    private suspend fun reply(thread: AlertThread, text: String) {
        try {
            actions.reply(thread.accountId, thread.repo, thread.number, text)
        } catch (_: GitHubException) {
            // Not repeated, since the comment may have arrived although the answer didn't.
            return alerts.showNotSent(thread, text)
        }
        actions.markRead(thread.accountId, thread.id)
    }

    private companion object {
        const val WIDGET_MINUTES = 30
    }
}

private class AlertResponses(
    private val respond: (UNNotificationResponse, onDone: () -> Unit) -> Unit,
) : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) = respond(didReceiveNotificationResponse, withCompletionHandler)

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) = withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList)
}
