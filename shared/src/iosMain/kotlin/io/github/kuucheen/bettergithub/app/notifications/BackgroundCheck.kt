package io.github.kuucheen.bettergithub.app.notifications

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.darwin.dispatch_get_main_queue

/** Runs [check] from time to time while the app is closed. iOS decides when, depending on how often the app is used. */
@OptIn(ExperimentalForeignApi::class)
internal class BackgroundCheck(private val scope: CoroutineScope, private val check: suspend () -> Unit) {
    private val scheduler = BGTaskScheduler.sharedScheduler

    /** iOS only accepts this while the app is launching. */
    fun register() {
        scheduler.registerForTaskWithIdentifier(ID, dispatch_get_main_queue()) { task -> task?.let(::run) }
    }

    fun schedule(intervalMinutes: Int) {
        val request = BGAppRefreshTaskRequest(ID)
        request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(intervalMinutes * 60.0)
        // Fails where the user has turned off background activity.
        scheduler.submitTaskRequest(request, null)
    }

    fun cancel() = scheduler.cancelTaskRequestWithIdentifier(ID)

    private fun run(task: BGTask) {
        val job = scope.launch { check() }
        task.expirationHandler = { job.cancel() }
        job.invokeOnCompletion { task.setTaskCompletedWithSuccess(it == null) }
    }

    private companion object {
        /** Also in Info.plist. */
        const val ID = "io.github.kuucheen.bettergithub.notifications"
    }
}
