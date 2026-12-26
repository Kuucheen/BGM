package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.runtime.MonotonicFrameClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PlaceholderFadeTest {
    private class Frames(private val test: TestScope) : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(16)
            return onFrame(test.currentTime * 1_000_000)
        }
    }

    private fun TestScope.fade() = PlaceholderFade(CoroutineScope(backgroundScope.coroutineContext + Frames(this)))

    @Test
    fun shortLoadingShowsNothing() = runTest {
        val fade = fade()
        fade.enter()
        advanceTimeBy(150)
        fade.leave()
        advanceTimeBy(1_000)
        assertEquals(0f, fade.alpha)
    }

    @Test
    fun longLoadingFadesIn() = runTest {
        val fade = fade()
        fade.enter()
        advanceTimeBy(PlaceholderFade.DELAY_MILLIS + 80)
        assertTrue(fade.alpha > 0f && fade.alpha < 1f)
        advanceTimeBy(1_000)
        assertEquals(1f, fade.alpha)
    }

    @Test
    fun placeholdersThatFollowOthersStayVisible() = runTest {
        val fade = fade()
        fade.enter()
        advanceTimeBy(1_000)
        fade.leave()
        advanceTimeBy(50)
        fade.enter()
        advanceTimeBy(1_000)
        assertEquals(1f, fade.alpha)
        fade.leave()
        advanceTimeBy(1_000)
        assertEquals(0f, fade.alpha)
    }
}
