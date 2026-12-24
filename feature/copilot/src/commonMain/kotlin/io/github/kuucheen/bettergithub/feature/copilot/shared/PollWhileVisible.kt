package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Duration
import kotlinx.coroutines.delay

/** Calls [poll] every [interval] while [active], but only as long as the user can see the screen. */
@Composable
internal fun PollWhileVisible(active: Boolean, interval: Duration, poll: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentPoll by rememberUpdatedState(poll)
    LaunchedEffect(lifecycle, active, interval) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(interval)
                currentPoll()
            }
        }
    }
}
