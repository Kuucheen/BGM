package io.github.kuucheen.bettergithub.app.widgets

import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * Loads new content for the widgets whenever the app comes or goes. The app does that for them, so that the token never has to leave it.
 * Between these times the background check does it, see `BackgroundCheck`.
 */
internal class WidgetRefresh(private val sync: WidgetSync, private val host: IosWidgetHost, private val scope: CoroutineScope) {
    private var loadedEverythingAt: Instant? = null

    fun start() {
        if (!host.canShare) return
        sync.start(scope, everything = true)
        observe(UIApplicationDidBecomeActiveNotification) { scope.launch { loadEverything() } }
        observe(UIApplicationDidEnterBackgroundNotification) { refreshBeforeSleep() }
    }

    suspend fun hasWidgets(): Boolean = host.installed().isNotEmpty()

    /** iOS doesn't tell when a widget is added, so there has to be something to show for every kind in advance. */
    private suspend fun loadEverything() {
        val now = Clock.System.now()
        if (loadedEverythingAt?.let { now - it < EVERYTHING_INTERVAL } == true) return
        loadedEverythingAt = now
        if (!sync.refresh(everything = true)) loadedEverythingAt = null
    }

    /** People often change what the widgets show, for example by reading notifications. iOS grants a few seconds for this. */
    private fun refreshBeforeSleep() {
        val application = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        val job = scope.launch { if (hasWidgets()) sync.refresh() }
        task = application.beginBackgroundTaskWithExpirationHandler { job.cancel() }
        job.invokeOnCompletion { application.endBackgroundTask(task) }
    }

    private fun observe(name: String?, action: () -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { action() }
    }

    private companion object {
        val EVERYTHING_INTERVAL = 30.minutes
    }
}
