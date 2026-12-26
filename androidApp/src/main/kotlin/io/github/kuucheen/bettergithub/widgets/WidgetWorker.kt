package io.github.kuucheen.bettergithub.widgets

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.kuucheen.bettergithub.app.widgets.WidgetSync
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Loads new content for all widgets on the home screen. */
internal class WidgetWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters), KoinComponent {
    private val sync: WidgetSync by inject()
    private val host: AndroidWidgetHost by inject()

    override suspend fun doWork(): Result = when {
        host.isEmpty || sync.refresh() -> Result.success()
        runAttemptCount < MAX_ATTEMPTS -> Result.retry()
        else -> Result.failure()
    }

    companion object {
        private const val REGULAR = "widgets"
        private const val NOW = "widgets-now"
        private const val INTERVAL_MINUTES = 30L
        private const val MAX_ATTEMPTS = 3
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<WidgetWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(REGULAR, ExistingPeriodicWorkPolicy.KEEP, work)
        }

        /** Replaces work that is already running, which may have started before the latest widget was added. */
        fun refreshNow(context: Context) {
            val work = OneTimeWorkRequestBuilder<WidgetWorker>().setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, work)
        }

        fun cancel(context: Context) = with(WorkManager.getInstance(context)) {
            cancelUniqueWork(REGULAR)
            cancelUniqueWork(NOW)
        }
    }
}
