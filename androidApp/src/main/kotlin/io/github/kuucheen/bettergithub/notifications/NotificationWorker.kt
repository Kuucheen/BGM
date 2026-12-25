package io.github.kuucheen.bettergithub.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationCheck
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Looks for new notifications in regular intervals, because GitHub doesn't push them to other apps. */
internal class NotificationWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters), KoinComponent {
    private val check: NotificationCheck by inject()
    private val github: GitHubClient by inject()
    private val notifications: SystemNotifications by inject()

    override suspend fun doWork(): Result {
        if (!notifications.areAllowed) return Result.success()
        val result = check.run()
        notifications.dismiss(result.outdated)
        val avatars = result.alerts.map { it.avatarUrl }.distinct().associateWith { loadAvatar(it) }
        // The latest comes last, because Android puts that on top.
        result.alerts.sortedBy { it.updatedAt }.forEach { notifications.show(it, avatars[it.avatarUrl]) }
        return Result.success()
    }

    private suspend fun loadAvatar(url: String): Bitmap? = try {
        github.getBytes(url, accept = "image/*").let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    } catch (_: GitHubException) {
        null
    }

    companion object {
        private const val NAME = "notifications"

        fun schedule(context: Context, intervalMinutes: Int) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
            val work = PeriodicWorkRequestBuilder<NotificationWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES).setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, work)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
