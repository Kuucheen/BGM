package io.github.kuucheen.bettergithub.app.notifications

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import io.github.kuucheen.bettergithub.feature.notifications.background.Alert
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionAuthenticationRequired
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTextInputNotificationAction
import platform.UserNotifications.UNUserNotificationCenter

internal enum class AlertAction(val title: String) { Done("Mark as done"), Read("Mark as read"), Reply("Reply") }

/** The thread a notification of the system is about. */
internal class AlertThread(val accountId: String, val id: String, val repo: RepoId, val number: Int, val title: String, val url: String) {
    fun toUserInfo(): Map<Any?, String> =
        mapOf("account" to accountId, "thread" to id, "owner" to repo.owner, "repo" to repo.name, "number" to "$number", "title" to title, "url" to url)

    companion object {
        fun of(notification: UNNotification): AlertThread? {
            val info = notification.request.content.userInfo
            fun value(name: String) = info[name] as? String
            return AlertThread(
                accountId = value("account") ?: return null,
                id = value("thread") ?: return null,
                repo = RepoId(value("owner") ?: return null, value("repo") ?: return null),
                number = value("number")?.toIntOrNull() ?: 0,
                title = value("title").orEmpty(),
                url = value("url") ?: return null,
            )
        }
    }
}

/** Shows alerts as notifications of iOS: one per thread, grouped by repository. */
internal class SystemAlerts(private val center: UNUserNotificationCenter) {
    fun registerActions() {
        val done = UNNotificationAction.actionWithIdentifier(AlertAction.Done.name, AlertAction.Done.title, UNNotificationActionOptionNone)
        val read = UNNotificationAction.actionWithIdentifier(AlertAction.Read.name, AlertAction.Read.title, UNNotificationActionOptionNone)
        val reply = UNTextInputNotificationAction.actionWithIdentifier(
            AlertAction.Reply.name, AlertAction.Reply.title, UNNotificationActionOptionAuthenticationRequired,
            textInputButtonTitle = "Comment", textInputPlaceholder = "Leave a comment",
        )
        center.setNotificationCategories(setOf(category(THREAD, listOf(done, read)), category(CONVERSATION, listOf(done, read, reply))))
    }

    fun show(alert: Alert) {
        val thread = AlertThread(alert.accountId, alert.threadId, alert.repo, alert.number ?: 0, alert.title, alert.url)
        val content = content(thread, alert.title, alert.text).apply {
            setSubtitle(listOfNotNull(alert.origin, alert.accountLogin).joinToString(" · "))
            setThreadIdentifier(alert.groupKey)
            setCategoryIdentifier(if (alert.canReply) CONVERSATION else THREAD)
            if (alert.category == ReasonCategory.Watching) {
                setInterruptionLevel(UNNotificationInterruptionLevel.UNNotificationInterruptionLevelPassive)
            } else {
                setSound(UNNotificationSound.defaultSound)
            }
        }
        post(alert.threadId, content)
    }

    fun showNotSent(thread: AlertThread, reply: String) =
        post(thread.id, content(thread, "Your reply wasn't sent", reply).apply { setSubtitle(thread.title) })

    fun dismiss(threadIds: Collection<String>) = center.removeDeliveredNotificationsWithIdentifiers(threadIds.toList())

    /** Removes what belongs to accounts that are no longer signed in. */
    fun keepOnly(accountIds: Set<String>) = center.getDeliveredNotificationsWithCompletionHandler { shown ->
        val outdated = shown.orEmpty().filterIsInstance<UNNotification>().filter { AlertThread.of(it)?.accountId !in accountIds }
        dismiss(outdated.map { it.request.identifier })
    }

    private fun category(name: String, actions: List<UNNotificationAction>) =
        UNNotificationCategory.categoryWithIdentifier(name, actions, emptyList<Any>(), UNNotificationCategoryOptionNone)

    private fun content(thread: AlertThread, title: String, text: String) = UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(text)
        setUserInfo(thread.toUserInfo())
    }

    private fun post(id: String, content: UNMutableNotificationContent) =
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger = null), withCompletionHandler = null)

    private companion object {
        const val THREAD = "thread"
        const val CONVERSATION = "conversation"
    }
}
