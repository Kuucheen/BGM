package io.github.kuucheen.bettergithub.core.markup.html

import com.fleeksoft.ksoup.nodes.Element

/** Reads tables and works out which column each cell is in. [content] reads what is inside a cell. */
internal class TableParser(private val content: (Element) -> List<Block>) {
    fun parse(table: Element): HtmlTable? {
        // For every column, how many more rows are covered by a cell from further up.
        val covered = mutableListOf<Int>()
        val rows = rowsOf(table).map { row -> parseRow(row, covered) }.filter { it.cells.isNotEmpty() }
        val columnCount = rows.maxOfOrNull { row -> row.cells.maxOf { it.column + it.columnSpan } } ?: return null
        return HtmlTable(columnCount, rows)
    }

    private fun rowsOf(table: Element): List<Element> = table.children().flatMap { child ->
        when (child.normalName()) {
            "tr" -> listOf(child)
            "thead", "tbody", "tfoot" -> child.children().filter { it.normalName() == "tr" }
            else -> emptyList()
        }
    }

    private fun parseRow(row: Element, covered: MutableList<Int>): TableRow {
        var column = 0
        fun skipCovered() {
            while (covered.getOrElse(column) { 0 } > 0) covered[column] = covered[column++] - 1
        }
        val cells = row.children().filter { it.normalName() == "td" || it.normalName() == "th" }.mapNotNull { cell ->
            skipCovered()
            if (column >= MAX_COLUMNS) return@mapNotNull null
            val columnSpan = cell.span("colspan").coerceAtMost(MAX_COLUMNS - column)
            val rowSpan = cell.span("rowspan")
            val isHeader = cell.normalName() == "th"
            val parsed = TableCell(column, columnSpan, rowSpan, isHeader, alignOf(cell, row, isHeader), content(cell))
            repeat(columnSpan) {
                while (covered.size <= column) covered += 0
                covered[column++] = rowSpan - 1
            }
            parsed
        }
        while (column < covered.size) if (covered[column] > 0) skipCovered() else column++
        return TableRow(cells, isHeader = cells.isNotEmpty() && cells.all { it.isHeader })
    }

    private fun Element.span(name: String): Int = (attr(name).toIntOrNull() ?: 1).coerceIn(1, MAX_SPAN)

    private fun alignOf(cell: Element, row: Element, isHeader: Boolean): Align =
        when (cell.attr("align").ifEmpty { row.attr("align") }.lowercase()) {
            "left" -> Align.Start
            "center" -> Align.Center
            "right" -> Align.End
            else -> if (isHeader) Align.Center else Align.Start
        }

    private companion object {
        const val MAX_SPAN = 1000

        /** Wider tables can't be laid out. */
        const val MAX_COLUMNS = 150
    }
}
