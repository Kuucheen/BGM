package io.github.kuucheen.bettergithub.core.markup.web

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * When something above the reader changes its size, the page scrolls by itself in the same frame, so that nothing seems to move. The
 * list around it has to follow at the moment that has happened: if it was earlier, the page would be scrolled twice.
 *
 * [deliver] receives the messages with new heights at the right time, and [goBack] undoes scrolling that has no such reason.
 * [wait] runs an action a little later.
 */
internal class PageShifts(
    private val deliver: (PageMessage) -> Unit,
    private val goBack: () -> Unit,
    private val wait: (() -> Unit) -> Unit,
) {
    private class Shift(val message: PageMessage, val distance: Float)

    private val waiting = ArrayDeque<Shift>()

    /** How far the page scrolled without the list, which has to stay like this while the reader scrolls both of them. In pixels. */
    var ahead = 0
        private set

    /** Counts what happened, so that only the last wait has an effect. */
    private var events = 0

    /** The page wants to move by [distance], and has already moved by [scrolled]. Both are in pixels. */
    fun add(message: PageMessage, distance: Float, scrolled: Int) {
        if (distance == 0f && waiting.isEmpty()) return deliver(message)
        waiting += Shift(message, distance)
        follow(scrolled)
    }

    /** The page is now [scrolled] pixels away from where the list has it. */
    fun onScroll(scrolled: Int) = follow(scrolled)

    private fun follow(scrolled: Int) {
        var sum = 0f
        val sums = waiting.map { shift -> (sum + shift.distance).also { sum = it } }
        val count = sums.indexOfLast { abs(it - scrolled) <= TOLERANCE } + 1
        val event = ++events
        val isSettled = count > 0 && count == waiting.size
        // Before the list hears about it, because it moves at once if somebody is scrolling.
        ahead = if (isSettled) 0 else scrolled - (sums.getOrNull(count - 1) ?: 0f).roundToInt()
        repeat(count) { deliver(waiting.removeFirst().message) }
        if (isSettled) return
        wait { if (event == events) giveUp() }
    }

    private fun giveUp() {
        ahead = 0
        while (waiting.isNotEmpty()) deliver(waiting.removeFirst().message)
        goBack()
    }

    private companion object {
        /** Browsers round to whole pixels. */
        const val TOLERANCE = 3f
    }
}
