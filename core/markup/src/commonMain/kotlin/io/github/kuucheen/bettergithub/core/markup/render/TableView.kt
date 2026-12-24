package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.TableCell

/** A cell and the row it starts in, counted from the first row that is drawn. */
private class PlacedCell(val row: Int, val cell: TableCell)

/** Where everything ended up, for drawing lines and backgrounds. */
private class Grid(val rowEdges: List<Int>, val width: Int, val cells: List<Rect>)

@Composable
internal fun TableView(block: Block.Table) {
    val table = block.table
    val colors = PrimerTheme.colors
    val density = LocalDensity.current
    val markup = LocalMarkup.current
    val state = remember(table, density) { markup.document.tableState(table, density) }
    val cells = remember(block) { block.rows.flatMapIndexed { row, index -> table.rows[index].cells.map { PlacedCell(row, it) } } }
    val headerCount = remember(table) { table.rows.takeWhile { it.isHeader }.size }
    var available by remember { mutableIntStateOf(0) }
    var grid by remember { mutableStateOf<Grid?>(null) }
    Layout(
        content = { cells.forEach { CellView(it.cell) } },
        modifier = Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                if (constraints.hasBoundedWidth) available = constraints.maxWidth
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .horizontalScroll(state.scroll)
            .drawBehind {
                val current = grid ?: return@drawBehind
                current.rowEdges.zipWithNext().forEachIndexed { row, (top, bottom) ->
                    val isStriped = (block.rows.first + row - headerCount).let { it > 0 && it % 2 == 1 }
                    val size = Size(current.width.toFloat(), (bottom - top).toFloat())
                    if (isStriped) drawRect(colors.background.muted, Offset(0f, top.toFloat()), size)
                }
                val line = LINE.toPx()
                current.cells.forEach { drawRect(colors.border.default, it.topLeft, it.size, style = Stroke(line)) }
            },
    ) { measurables, constraints ->
        val line = LINE.roundToPx()
        val comfortable = COMFORTABLE_WIDTH.roundToPx()
        state.include(columnNeeds(measurables, cells, table.columnCount, comfortable))
        val widths = state.needs.widths(available - line, comfortable)
        val columnEdges = widths.runningFold(line / 2) { edge, width -> edge + width }

        fun widthOf(cell: TableCell) = columnEdges[cell.column + cell.columnSpan] - columnEdges[cell.column]
        val placeables = measurables.zip(cells) { measurable, cell -> measurable.measure(Constraints.fixedWidth(widthOf(cell.cell))) }
        val heights = rowHeights(cells, placeables.map { it.height }, block.rows.count())
        val rowEdges = heights.runningFold(line / 2) { edge, height -> edge + height }

        fun bottomOf(cell: PlacedCell) = rowEdges[minOf(cell.row + cell.cell.rowSpan, heights.size)]
        val width = columnEdges.last() + line - line / 2
        val isLastPart = block.rows.last == table.rows.lastIndex
        // The next part of the table starts with the line this one ends with.
        val height = rowEdges.last() + if (isLastPart) line - line / 2 else -(line / 2)
        grid = Grid(
            rowEdges,
            width,
            cells.map {
                Rect(
                    columnEdges[it.cell.column].toFloat(), rowEdges[it.row].toFloat(),
                    columnEdges[it.cell.column + it.cell.columnSpan].toFloat(), bottomOf(it).toFloat(),
                )
            },
        )
        // A table narrower than the screen starts at its left side.
        layout(maxOf(width, constraints.minWidth), height) {
            placeables.zip(cells) { placeable, cell ->
                val top = rowEdges[cell.row]
                placeable.place(columnEdges[cell.cell.column], top + (bottomOf(cell) - top - placeable.height) / 2)
            }
        }
    }
}

@Composable
private fun CellView(cell: TableCell) {
    val markup = LocalMarkup.current
    val text = if (cell.isHeader) markup.text.copy(fontWeight = FontWeight.SemiBold) else markup.text
    Box(Modifier.padding(horizontal = if (markup.isCompact) 8.dp else 12.dp, vertical = 6.dp)) {
        CompositionLocalProvider(LocalMarkup provides markup.copy(text = text, align = cell.align)) { Blocks(cell.blocks) }
    }
}

private fun columnNeeds(measurables: List<IntrinsicMeasurable>, cells: List<PlacedCell>, columnCount: Int, comfortable: Int): ColumnNeeds {
    val least = MutableList(columnCount) { 0 }
    val most = MutableList(columnCount) { 0 }
    fun List<Int>.across(cell: TableCell) = subList(cell.column, cell.column + cell.columnSpan).sum()
    measurables.zip(cells).sortedBy { it.second.cell.columnSpan }.forEach { (measurable, placed) ->
        val cell = placed.cell
        val last = cell.column + cell.columnSpan - 1
        val cellMost = measurable.maxIntrinsicWidth(Constraints.Infinity)
        // Long addresses may break in the middle.
        val cellLeast = measurable.minIntrinsicWidth(Constraints.Infinity).coerceAtMost(minOf(comfortable, cellMost))
        most[last] += (cellMost - most.across(cell)).coerceAtLeast(0)
        least[last] += (cellLeast - least.across(cell)).coerceAtLeast(0)
    }
    return ColumnNeeds(least, most)
}

private fun rowHeights(cells: List<PlacedCell>, cellHeights: List<Int>, rowCount: Int): List<Int> {
    val heights = MutableList(rowCount) { 0 }
    cells.zip(cellHeights).sortedBy { it.first.cell.rowSpan }.forEach { (placed, height) ->
        val last = minOf(placed.row + placed.cell.rowSpan, rowCount) - 1
        heights[last] += (height - heights.subList(placed.row, last + 1).sum()).coerceAtLeast(0)
    }
    return heights
}

private val LINE = 1.dp
private val COMFORTABLE_WIDTH = 240.dp
