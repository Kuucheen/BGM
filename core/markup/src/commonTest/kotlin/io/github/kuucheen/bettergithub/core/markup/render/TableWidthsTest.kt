package io.github.kuucheen.bettergithub.core.markup.render

import kotlin.test.Test
import kotlin.test.assertEquals

class TableWidthsTest {
    @Test
    fun narrowTablesKeepTheirTextOnOneLine() {
        assertEquals(listOf(50, 100), ColumnNeeds(listOf(20, 30), listOf(50, 100)).widths(available = 400, comfortable = 200))
    }

    @Test
    fun longColumnsWrapToFit() {
        val widths = ColumnNeeds(listOf(40, 40), listOf(60, 900)).widths(available = 400, comfortable = 200)
        assertEquals(listOf(60, 340), widths)
    }

    @Test
    fun tablesWithManyColumnsScroll() {
        val needs = ColumnNeeds(List(5) { 80 }, listOf(90, 500, 500, 500, 150))
        assertEquals(listOf(90, 200, 200, 200, 150), needs.widths(available = 400, comfortable = 200))
    }

    @Test
    fun partsOfTheSameTableAgree() {
        val merged = ColumnNeeds(listOf(10, 50), listOf(20, 60)).merge(ColumnNeeds(listOf(30, 5), listOf(40, 7)))
        assertEquals(ColumnNeeds(listOf(30, 50), listOf(40, 60)), merged)
    }
}
