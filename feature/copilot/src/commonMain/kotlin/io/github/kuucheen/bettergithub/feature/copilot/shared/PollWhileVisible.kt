package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay

/**
 * Calls [poll] every [interval] while [active], but only as long as the user can see the screen. It returns whether GitHub
 * answered. As long as it doesn't, for example because there were too many requests, the pauses get longer.
 */
@Composable
internal fun PollWhileVisible(active: Boolean, interval: Duration, poll: suspend () -> Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentPoll by rememberUpdatedState(poll)
    LaunchedEffect(lifecycle, active, interval) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var pause = interval
            while (true) {
                delay(pause)
                pause = if (currentPoll()) interval else minOf(pause * 2, LONGEST_PAUSE)
            }
        }
    }
}

private val LONGEST_PAUSE = 5.minutes
