package io.github.kuucheen.bettergithub.core.markup.web

import kotlin.test.Test
import kotlin.test.assertEquals

class PageShiftsTest {
    private val delivered = mutableListOf<Float>()
    private val waits = mutableListOf<() -> Unit>()
    private var returns = 0
    private val shifts = PageShifts({ delivered += it.height }, { returns++ }, { waits += it })

    private fun height(height: Float) = PageMessage("height", height = height)

    @Test
    fun heightsWithoutShiftsAreDeliveredAtOnce() {
        shifts.add(height(100f), distance = 0f, scrolled = 0)
        assertEquals(listOf(100f), delivered)
    }

    @Test
    fun shiftsWaitForThePageToScroll() {
        shifts.add(height(100f), distance = 50f, scrolled = 0)
        shifts.add(height(120f), distance = 20f, scrolled = 0)
        assertEquals(emptyList(), delivered)
        shifts.onScroll(51)
        assertEquals(listOf(100f), delivered)
        // The list has followed by 50 already.
        shifts.onScroll(20)
        assertEquals(listOf(100f, 120f), delivered)
        waits.forEach { it() }
        assertEquals(0, returns)
    }

    @Test
    fun thePageStaysAheadUntilTheListKnowsWhy() {
        shifts.onScroll(50)
        assertEquals(50, shifts.ahead)
        shifts.add(height(100f), distance = 50f, scrolled = 50)
        assertEquals(listOf(100f), delivered)
        assertEquals(0, shifts.ahead)
    }

    @Test
    fun shiftsAreDeliveredEvenIfThePageNeverScrolls() {
        shifts.add(height(100f), distance = 50f, scrolled = 0)
        waits.forEach { it() }
        assertEquals(listOf(100f), delivered)
    }

    @Test
    fun otherScrollingIsUndone() {
        shifts.onScroll(300)
        assertEquals(0, returns)
        waits.forEach { it() }
        assertEquals(1, returns)
        assertEquals(0, shifts.ahead)
    }
}
