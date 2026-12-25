package io.github.kuucheen.bettergithub.feature.actions.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay

/**
 * Calls [refresh] again and again, but only while [enabled] and as long as somebody is looking at the screen. It returns whether
 * GitHub answered. As long as it doesn't, for example because there were too many requests, the pauses get longer.
 */
@Composable
fun PollWhileVisible(enabled: Boolean, interval: Duration, refresh: suspend () -> Boolean) {
    val lifecycle = LocalLifecycleOwner.current
    val currentRefresh by rememberUpdatedState(refresh)
    LaunchedEffect(lifecycle, enabled, interval) {
        if (!enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var pause = interval
            while (true) {
                delay(pause)
                pause = if (currentRefresh()) interval else minOf(pause * 2, LONGEST_PAUSE)
            }
        }
    }
}

private val LONGEST_PAUSE = 5.minutes

/** The current time. It moves on every second while [ticking], for showing how long something has been running. */
@Composable
fun rememberNow(ticking: Boolean): Instant {
    var now by remember(ticking) { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(ticking) {
        while (ticking) {
            delay(1.seconds)
            now = Clock.System.now()
        }
    }
    return now
}
