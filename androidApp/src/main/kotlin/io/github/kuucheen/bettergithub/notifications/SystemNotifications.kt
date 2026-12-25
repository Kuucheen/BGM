package io.github.kuucheen.bettergithub.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import io.github.kuucheen.bettergithub.MainActivity
import io.github.kuucheen.bettergithub.R
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import io.github.kuucheen.bettergithub.feature.notifications.background.Alert

/** Shows alerts as notifications of Android: one per thread, grouped by repository, with a channel for each category. */
internal class SystemNotifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    /** False while the permission is missing or the user turned everything off in the system settings. */
    val areAllowed get() = manager.areNotificationsEnabled()

    fun createChannels() = manager.createNotificationChannelsCompat(
        ReasonCategory.entries.map { category ->
            val importance = if (category == ReasonCategory.Watching) NotificationManagerCompat.IMPORTANCE_LOW else NotificationManagerCompat.IMPORTANCE_DEFAULT
            NotificationChannelCompat.Builder(category.name, importance).setName(category.title).setDescription(category.description).build()
        },
    )

    fun show(alert: Alert, avatar: Bitmap?) {
        val notification = builder(alert.category.name, alert.title, alert.text, open(alert))
            .setSubText(listOfNotNull(alert.origin, alert.accountLogin).joinToString(" · "))
            .setLargeIcon(avatar)
            .setWhen(alert.updatedAt.toEpochMilliseconds())
            .setGroup(alert.groupKey)
            .addAction(action(alert, AlertAction.Done))
            .addAction(action(alert, AlertAction.Read))
        if (alert.canReply) notification.addAction(replyAction(alert))
        post(alert.threadId, notification.build())
        post(alert.groupKey, summary(alert))
    }

    /** Replaces the notification while a reply is on its way, which also tells Android that the input was received. */
    fun showSending(order: AlertOrder) =
        post(order.threadId, builder(ReasonCategory.Conversations.name, order.title, "Sending your reply…", null).setSilent(true).setTimeoutAfter(SENDING_TIMEOUT).build())

    fun showNotSent(order: AlertOrder) {
        val open = open(order.url, order.accountId, order.threadId)
        post(order.threadId, builder(ReasonCategory.Conversations.name, "Your reply wasn't sent", order.reply.orEmpty(), open).setSubText(order.title).build())
    }

    fun dismiss(threadIds: Collection<String>) {
        if (threadIds.isEmpty()) return
        val ids = threadIds.toSet()
        val (dismissed, others) = manager.activeNotifications.partition { it.tag in ids }
        dismissed.forEach { manager.cancel(it.tag, ID) }
        // A summary doesn't go away by itself when the app removes the last notification of its group.
        val groups = others.filterNot { it.notification.isSummary }.mapTo(HashSet()) { it.notification.group }
        others.filter { it.notification.isSummary && it.notification.group !in groups }.forEach { manager.cancel(it.tag, it.id) }
    }

    /** Removes what belongs to accounts that are no longer signed in. */
    fun keepOnly(accountIds: Set<String>) = manager.activeNotifications
        .filter { active -> active.notification.group?.substringBefore('/')?.let { it !in accountIds } == true }
        .forEach { manager.cancel(it.tag, it.id) }

    private val Notification.isSummary get() = flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun builder(channel: String, title: String, text: String, onClick: PendingIntent?) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.accent))
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(onClick)
        .setAutoCancel(true)

    private fun summary(alert: Alert) = NotificationCompat.Builder(context, alert.category.name)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.accent))
        .setSubText(listOfNotNull("${alert.repo}", alert.accountLogin).joinToString(" · "))
        .setGroup(alert.groupKey)
        .setGroupSummary(true)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
        .setAutoCancel(true)
        .build()

    private fun open(alert: Alert) = open(alert.url, alert.accountId, alert.threadId)

    private fun open(url: String, accountId: String, threadId: String): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url), context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ACCOUNT, accountId)
            .putExtra(MainActivity.EXTRA_THREAD, threadId)
        return PendingIntent.getActivity(context, threadId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(alert: Alert, action: AlertAction) =
        NotificationCompat.Action.Builder(0, action.title, AlertActionReceiver.intent(context, alert.order(action), PendingIntent.FLAG_IMMUTABLE)).build()

    private fun replyAction(alert: Alert) = NotificationCompat.Action
        // Android writes the text into the intent, so it can't be immutable.
        .Builder(0, AlertAction.Reply.title, AlertActionReceiver.intent(context, alert.order(AlertAction.Reply), PendingIntent.FLAG_MUTABLE))
        .addRemoteInput(RemoteInput.Builder(AlertActionReceiver.REPLY_TEXT).setLabel("Leave a comment").build())
        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
        .setAuthenticationRequired(true)
        .build()

    private fun Alert.order(action: AlertAction) = AlertOrder(action, accountId, threadId, "$repo", number ?: 0, title, url)

    @SuppressLint("MissingPermission") // Android ignores the call without the permission.
    private fun post(tag: String, notification: Notification) = manager.notify(tag, ID, notification)

    private companion object {
        const val ID = 1
        const val SENDING_TIMEOUT = 10 * 60_000L
    }
}
