package io.github.kuucheen.bettergithub.core.markup.html

import androidx.compose.runtime.Immutable

/** A piece of a document that can be an entry of its own in a long list. [gapBefore] is in dp, before any scaling. */
@Immutable
internal class Section(val block: Block, val gapBefore: Int, val anchors: Set<String>)

/** Rows of a table that are shown together. Longer tables are split so that a list only has to draw the visible part. */
private const val ROWS_PER_SECTION = 20

internal const val GAP = 16
private const val HEADING_GAP = 24
private const val ITEM_GAP = 4

/** Splits a document into pieces small enough to scroll smoothly: every item of a list and every part of a table is one. */
internal fun List<Block>.toSections(): List<Section> {
    val sections = mutableListOf<Section>()
    forEachIndexed { index, block ->
        val gap = if (index == 0) 0 else gapBetween(this[index - 1], block)
        block.split().forEachIndexed { part, piece ->
            val gapInside = if (block is Block.Items) itemGap(block) else 0
            sections += Section(piece, if (part == 0) gap else gapInside, piece.allAnchors().toSet())
        }
    }
    return sections
}

internal fun itemGap(list: Block.Items): Int = if (list.isLoose) GAP else ITEM_GAP

private fun Block.split(): List<Block> = when (this) {
    is Block.Items -> items.map { Block.Items(listOf(it), isLoose, labelLength) }
    is Block.Table -> table.rowGroups().map { Block.Table(table, it) }
    else -> listOf(this)
}

/** Never separates rows that share a cell. */
private fun HtmlTable.rowGroups(): List<IntRange> {
    val groups = mutableListOf<IntRange>()
    var start = 0
    var connectedUntil = 0
    rows.forEachIndexed { index, row ->
        if (index - start >= ROWS_PER_SECTION && index > connectedUntil) {
            groups += start until index
            start = index
        }
        connectedUntil = maxOf(connectedUntil, index + row.cells.maxOf { it.rowSpan } - 1)
    }
    groups += start..rows.lastIndex
    return groups
}

/** The space between two blocks. Like in GitHub's style sheet the larger margin wins. */
internal fun gapBetween(previous: Block, next: Block): Int {
    val above = when (next) {
        is Block.Heading, Block.Rule -> HEADING_GAP
        else -> 0
    }
    val below = when {
        previous is Block.Rule -> HEADING_GAP
        previous is Block.Paragraph && previous.isTight -> tightGap(next)
        else -> GAP
    }
    return maxOf(above, below)
}

private fun tightGap(next: Block): Int = when (next) {
    is Block.Items -> ITEM_GAP
    is Block.Paragraph -> 0
    else -> 2 * ITEM_GAP
}
