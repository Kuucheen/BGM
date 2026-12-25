package io.github.kuucheen.bettergithub.core.ui

import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenModelTest {
    private val scheduler = StandardTestDispatcher()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(scheduler)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** GitHub, which has a [star], and a screen that shows it. Every request takes a second. */
    private class StarModel : ScreenModel() {
        var star = false
        var fails = false
        val requests = mutableListOf<String>()

        val shown = freshLoader {
            val answer = star
            delay(1_000)
            answer
        }

        val names = pager({ it }) { cursor ->
            val answer = if (star) listOf("starred") else listOf("a", "b")
            delay(1_000)
            Page(answer, null).also { requests += "page $cursor" }
        }

        fun toggle() {
            val new = shown.state.value.valueOrNull != true
            shown.update { new }
            action("star", onError = { shown.update { !new } }) {
                delay(1_000)
                if (fails) throw GitHubException.NotFound()
                star = new
                requests += "star $new"
            }
        }

        fun create() = action("create") {
            delay(1_000)
            requests += "create"
        }
    }

    @Test
    fun sendsEveryOptimisticChangeInOrder() = runTest(scheduler) {
        val model = StarModel()
        model.shown.state
        advanceUntilIdle()
        repeat(3) {
            model.toggle()
            runCurrent()
        }
        assertEquals(setOf("star"), model.running.value)
        advanceUntilIdle()
        assertEquals(listOf("star true", "star false", "star true"), model.requests)
        assertEquals(LoadState.Loaded(true), model.shown.state.value)
        assertTrue(model.running.value.isEmpty())
    }

    @Test
    fun undoesAllWaitingChangesAfterAFailure() = runTest(scheduler) {
        val model = StarModel()
        model.shown.state
        advanceUntilIdle()
        model.fails = true
        repeat(3) { model.toggle() }
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(false), model.shown.state.value)
        model.fails = false
        model.toggle()
        advanceUntilIdle()
        assertEquals(listOf("star true"), model.requests)
    }

    @Test
    fun ignoresASecondTapWhileCreating() = runTest(scheduler) {
        val model = StarModel()
        repeat(2) { model.create() }
        advanceUntilIdle()
        assertEquals(listOf("create"), model.requests)
    }

    @Test
    fun keepsAChangeMadeDuringARefresh() = runTest(scheduler) {
        val model = StarModel()
        model.shown.state
        advanceUntilIdle()
        model.shown.refresh()
        runCurrent()
        model.toggle()
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(true), model.shown.state.value)
    }

    @Test
    fun loadsAListAgainThatChangedDuringARefresh() = runTest(scheduler) {
        val model = StarModel()
        model.names.state
        advanceUntilIdle()
        model.names.refresh()
        runCurrent()
        model.star = true
        model.names.update { listOf("starred") }
        advanceUntilIdle()
        assertEquals(listOf("starred"), model.names.state.value.items)
        assertEquals(3, model.requests.size)
    }
}
