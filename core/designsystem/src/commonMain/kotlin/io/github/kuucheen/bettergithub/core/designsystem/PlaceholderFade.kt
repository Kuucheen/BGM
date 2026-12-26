package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lets the placeholders inside [content] fade in only when loading takes a moment. What is stored on the device arrives after a few
 * frames, and placeholders for such a short time would look like a flicker. Use it around every screen.
 */
@Composable
fun CalmPlaceholders(content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val fade = remember(scope) { PlaceholderFade(scope) }
    CompositionLocalProvider(LocalPlaceholderFade provides fade, content = content)
}

/** All placeholders of a screen share one, so that those which replace others go on where these were. */
@Stable
internal class PlaceholderFade(private val scope: CoroutineScope) {
    var alpha by mutableFloatStateOf(0f)
        private set

    private var visible = 0
    private var appearing: Job? = null
    private var ending: Job? = null

    fun enter() {
        if (visible++ > 0) return
        ending?.cancel()
        if (appearing != null) return
        appearing = scope.launch {
            delay(DELAY_MILLIS)
            animate(0f, 1f, animationSpec = tween(FADE_MILLIS)) { value, _ -> alpha = value }
        }
    }

    fun leave() {
        if (--visible > 0) return
        ending = scope.launch {
            delay(PAUSE_MILLIS)
            appearing?.cancel()
            appearing = null
            alpha = 0f
        }
    }

    internal companion object {
        const val DELAY_MILLIS = 200L
        const val FADE_MILLIS = 150

        /** Placeholders that follow others within this time belong together. */
        const val PAUSE_MILLIS = 100L
    }
}

private val LocalPlaceholderFade = staticCompositionLocalOf<PlaceholderFade?> { null }

/** How visible a placeholder is at the moment. Read it in the draw phase. */
@Composable
internal fun rememberPlaceholderAlpha(): () -> Float {
    val fade = LocalPlaceholderFade.current ?: return { 1f }
    DisposableEffect(fade) {
        fade.enter()
        onDispose { fade.leave() }
    }
    return { fade.alpha }
}
