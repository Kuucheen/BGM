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
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay

/** Calls [refresh] again and again, but only while [enabled] and as long as somebody is looking at the screen. */
@Composable
fun PollWhileVisible(enabled: Boolean, interval: Duration, refresh: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    val currentRefresh by rememberUpdatedState(refresh)
    LaunchedEffect(lifecycle, enabled, interval) {
        if (!enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(interval)
                currentRefresh()
            }
        }
    }
}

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
