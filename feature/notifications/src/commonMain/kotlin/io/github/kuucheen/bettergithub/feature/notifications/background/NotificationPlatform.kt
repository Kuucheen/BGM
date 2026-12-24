package io.github.kuucheen.bettergithub.feature.notifications.background

import kotlinx.coroutines.flow.StateFlow

/** Whether the system lets the app show notifications. */
enum class NotificationPermission { Granted, NotAsked, Denied }

/**
 * What the app needs from the system to notify in the background. Each platform provides it through Koin. Where it is
 * missing, the inbox works as usual but the settings for system notifications are hidden.
 */
interface NotificationPlatform {
    val permission: StateFlow<NotificationPermission>

    /** Asks the user, or opens the system settings if the system no longer lets the app ask. */
    fun requestPermission()

    fun openSystemSettings()

    /** Starts, changes or stops the regular checks after a setting changed. */
    fun updateSchedule()

    /** Removes the system notifications of [threadIds], because the user dealt with them inside the app. */
    fun dismiss(threadIds: Collection<String>)
}
