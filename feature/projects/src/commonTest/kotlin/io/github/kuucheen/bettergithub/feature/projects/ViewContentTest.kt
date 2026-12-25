package io.github.kuucheen.bettergithub.feature.projects

import androidx.compose.foundation.lazy.items
import androidx.compose.ui.geometry.Rect
import io.github.kuucheen.bettergithub.feature.projects.board.CardPlace
import io.github.kuucheen.bettergithub.feature.projects.board.dropTarget
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectView
import io.github.kuucheen.bettergithub.feature.projects.model.SortKey
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.NO_VALUE
import io.github.kuucheen.bettergithub.feature.projects.view.contentOf
import io.github.kuucheen.bettergithub.feature.projects.view.idBefore
import io.github.kuucheen.bettergithub.feature.projects.view.moved
import io.github.kuucheen.bettergithub.feature.projects.view.sumOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ViewContentTest {
    private val items = listOf(
        item("a", status = "done", points = 2.0, labels = listOf("bug", "ui")),
        item("b", status = "todo", points = 8.0, sprint = "s3", labels = listOf("bug")),
        item("c"),
        item("d", status = "todo", points = 1.5, sprint = "s2"),
    )

    private fun content(layout: ViewLayout, arrangement: ViewArrangement, slice: String? = null, filter: String = "") = contentOf(
        ProjectView("v", 1, "View", layout, filter, listOf("title", "status"), arrangement), sampleFields, items, slice, null, sampleToday,
    )

    private fun ItemGroup.ids() = items.joinToString("") { it.id }

    @Test
    fun boardShowsAllOptionsWithItemsWithoutStatusFirst() {
        val columns = content(ViewLayout.BOARD_LAYOUT, ViewArrangement()).columns
        assertEquals(listOf("No Status", "Todo", "In progress", "Done"), columns.map { it.group.title })
        assertEquals(listOf("c", "bd", "", "a"), columns.map { it.group.ids() })
    }

    @Test
    fun boardWithIterationColumnsLeavesOutEmptyCompletedOnes() {
        val content = content(ViewLayout.BOARD_LAYOUT, ViewArrangement(columnsBy = "sprint", groupBy = "status"))
        assertEquals(listOf("No Sprint", "Sprint 2", "Sprint 3"), content.columns.map { it.group.title })
        assertEquals(listOf("Done", "No Status"), content.columns.first().lanes.map { it.title })
    }

    @Test
    fun tableGroupsPutMissingValuesLastAndSkipEmptyOnes() {
        val groups = content(ViewLayout.TABLE_LAYOUT, ViewArrangement(groupBy = "status")).groups
        assertEquals(listOf("Todo", "Done", "No Status"), groups.map { it.title })
        assertEquals(9.5, groups.first().items.sumOf(pointsField))
    }

    @Test
    fun sortingKeepsMissingValuesLastInBothDirections() {
        fun sorted(vararg keys: SortKey) = content(ViewLayout.TABLE_LAYOUT, ViewArrangement(sortBy = keys.toList())).groups.single().ids()
        assertEquals("dabc", sorted(SortKey("points")))
        assertEquals("badc", sorted(SortKey("points", descending = true)))
        assertEquals("bdac", sorted(SortKey("status")))
        assertEquals("dbac", sorted(SortKey("status"), SortKey("points")))
    }

    @Test
    fun slicesCountEveryLabel() {
        val arrangement = ViewArrangement(sliceBy = "labels")
        val slices = content(ViewLayout.TABLE_LAYOUT, arrangement).slices
        assertEquals(listOf("bug" to 2, "ui" to 1, "No Labels" to 2), slices.map { it.title to it.count })
        assertEquals("ab", content(ViewLayout.TABLE_LAYOUT, arrangement, slice = "bug").groups.single().ids())
        assertEquals("cd", content(ViewLayout.TABLE_LAYOUT, arrangement, slice = NO_VALUE).groups.single().ids())
        assertEquals("b", content(ViewLayout.TABLE_LAYOUT, arrangement, slice = "bug", filter = "status:Todo").groups.single().ids())
    }

    @Test
    fun moving() {
        fun move(id: String, after: String?) = items.moved(id, after).joinToString("") { it.id }
        assertEquals("cabd", move("c", null))
        assertEquals("bcda", move("a", "d"))
        assertEquals("abcd", move("b", "b"))
        assertEquals("b", items.idBefore("c"))
        assertNull(items.idBefore("a"))
    }

    @Test
    fun cardsLandInFrontOfTheNextOneBelowTheFinger() {
        fun place(id: String, top: Float) = CardPlace("todo", "", item(id), Rect(0f, top, 100f, top + 50f))
        val cards = listOf(place("b", 100f), place("a", 0f))
        assertEquals("a", dropTarget("todo", cards, 10f, null).beforeId)
        assertEquals("b", dropTarget("todo", cards, 40f, null).beforeId)
        assertNull(dropTarget("todo", cards, 140f, null).beforeId)
    }
}
