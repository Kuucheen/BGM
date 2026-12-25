package io.github.kuucheen.bettergithub.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.RemoteInput
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.background.AlertActions
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal enum class AlertAction(val title: String) { Done("Mark as done"), Read("Mark as read"), Reply("Reply") }

/** Something to do with a thread, on its way from a notification to GitHub. */
@Serializable
internal data class AlertOrder(
    val action: AlertAction,
    val accountId: String,
    val threadId: String,
    val repo: String = "",
    val number: Int = 0,
    val title: String = "",
    val url: String = "",
    val reply: String? = null,
) {
    /** Leaves the order to [AlertActionWorker], which waits for a connection and survives the end of the app. */
    fun enqueue(context: Context) {
        val work = OneTimeWorkRequestBuilder<AlertActionWorker>()
            .setInputData(workDataOf(AlertActionWorker.ORDER to Json.encodeToString(this)))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueue(work)
    }
}

/** Receives the buttons of notifications. */
internal class AlertActionReceiver : BroadcastReceiver(), KoinComponent {
    private val notifications: SystemNotifications by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val order = Json.decodeFromString<AlertOrder>(intent.getStringExtra(ORDER) ?: return)
        if (order.action == AlertAction.Reply) {
            val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_TEXT)?.toString()?.trim()
            if (text.isNullOrEmpty()) return
            notifications.showSending(order)
            order.copy(reply = text).enqueue(context)
        } else {
            notifications.dismiss(listOf(order.threadId))
            order.enqueue(context)
        }
    }

    companion object {
        const val REPLY_TEXT = "reply"
        private const val ORDER = "order"

        fun intent(context: Context, order: AlertOrder, mutability: Int): PendingIntent {
            // The address tells the intents of different notifications and buttons apart.
            val intent = Intent(context, AlertActionReceiver::class.java)
                .setData(Uri.fromParts("alert", "${order.threadId}/${order.action}", null))
                .putExtra(ORDER, Json.encodeToString(order))
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutability)
        }
    }
}

/** Carries out an [AlertOrder]. */
internal class AlertActionWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters), KoinComponent {
    private val actions: AlertActions by inject()
    private val notifications: SystemNotifications by inject()

    override suspend fun doWork(): Result {
        val order = Json.decodeFromString<AlertOrder>(inputData.getString(ORDER) ?: return Result.failure())
        if (order.action == AlertAction.Reply && runAttemptCount > 0) {
            // Android stopped the first attempt, and nobody knows whether the comment had already arrived.
            notifications.showNotSent(order)
            return Result.failure()
        }
        return try {
            when (order.action) {
                AlertAction.Done -> actions.markDone(order.accountId, order.threadId)
                AlertAction.Read -> actions.markRead(order.accountId, order.threadId)
                AlertAction.Reply -> reply(order)
            }
            Result.success()
        } catch (e: GitHubException) {
            when {
                order.action == AlertAction.Reply -> {
                    // Not repeated, since the comment may have arrived although the answer didn't.
                    notifications.showNotSent(order)
                    Result.failure()
                }
                (e is GitHubException.Network || e is GitHubException.Server || e is GitHubException.RateLimited) && runAttemptCount < MAX_ATTEMPTS -> Result.retry()
                else -> Result.failure()
            }
        }
    }

    private suspend fun reply(order: AlertOrder) {
        actions.reply(order.accountId, RepoId(order.repo.substringBefore('/'), order.repo.substringAfter('/')), order.number, order.reply.orEmpty())
        notifications.dismiss(listOf(order.threadId))
        order.copy(action = AlertAction.Read).enqueue(applicationContext)
    }

    companion object {
        const val ORDER = "order"
        private const val MAX_ATTEMPTS = 5
    }
}
