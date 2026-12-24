package io.github.kuucheen.bettergithub.core.markup.html

import androidx.compose.runtime.Immutable

/** One part of a document that takes the full width. */
@Immutable
internal sealed interface Block {
    /** Names that links inside the document can use to get here. */
    val anchors: List<String> get() = emptyList()

    class Paragraph(
        val parts: List<TextPart>,
        val align: Align = Align.Start,
        /** Text directly inside a list item, a table cell and the like, which has no margins. */
        val isTight: Boolean = false,
        override val anchors: List<String> = emptyList(),
    ) : Block

    class Heading(
        val level: Int,
        val parts: List<TextPart>,
        val align: Align = Align.Start,
        override val anchors: List<String> = emptyList(),
    ) : Block

    /** [source] is what the copy button copies. */
    class Code(val text: RichText, val source: String, override val anchors: List<String> = emptyList()) : Block

    class Quote(val blocks: List<Block>) : Block

    class Alert(val kind: AlertKind, val title: String, val blocks: List<Block>) : Block

    /** [labelLength] is the length of the longest number, also if this is only a part of the list. */
    class Items(
        val items: List<ListItem>,
        val isLoose: Boolean,
        val labelLength: Int = items.maxOfOrNull { it.marker.labelLength } ?: 0,
    ) : Block

    class Definitions(val entries: List<Definition>) : Block

    /** The [rows] of [table] that are shown here. */
    class Table(val table: HtmlTable, val rows: IntRange = table.rows.indices) : Block

    class Details(
        val summary: List<Block>,
        val blocks: List<Block>,
        val isOpen: Boolean,
        override val anchors: List<String> = emptyList(),
    ) : Block

    class Video(val url: String, val name: String) : Block

    /** Mermaid diagrams, formulas and maps, which github.com draws with scripts. */
    class Drawing(val kind: String, val source: String) : Block

    class SuggestedChange(val lines: List<SuggestedLine>) : Block

    /** Lines of a file that GitHub shows in place of a permanent link to them. */
    class Snippet(val title: String, val url: String, val subtitle: String, val lines: List<SnippetLine>) : Block

    /** The older messages at the end of a comment that was sent by email. */
    class QuotedEmail(val blocks: List<Block>) : Block

    class Footnotes(val notes: Block.Items) : Block

    data object Rule : Block
}

/** A line can hold text, or only images, which are laid out like the badges at the top of a README. */
@Immutable
internal sealed interface TextPart {
    class Words(val text: RichText) : TextPart

    class Images(val images: List<InlineImage>, val align: Align? = null) : TextPart
}

internal enum class AlertKind { Note, Tip, Important, Warning, Caution }

@Immutable
internal class ListItem(val marker: ListMarker, val blocks: List<Block>)

@Immutable
internal sealed interface ListMarker {
    val labelLength: Int get() = 0

    /** [depth] is 0 for a list that isn't inside another one. */
    data class Bullet(val depth: Int) : ListMarker

    data class Number(val label: String) : ListMarker {
        override val labelLength: Int get() = label.length
    }

    /** [index] counts the checkboxes of the whole document. */
    data class Task(val index: Int, val isChecked: Boolean) : ListMarker
}

@Immutable
internal class Definition(val term: List<Block>, val descriptions: List<List<Block>>)

@Immutable
internal class SuggestedLine(val isAddition: Boolean, val text: RichText)

@Immutable
internal class SnippetLine(val number: String, val text: RichText)

@Immutable
internal class HtmlTable(val columnCount: Int, val rows: List<TableRow>)

@Immutable
internal class TableRow(val cells: List<TableCell>, val isHeader: Boolean)

@Immutable
internal class TableCell(
    val column: Int,
    val columnSpan: Int,
    val rowSpan: Int,
    val isHeader: Boolean,
    val align: Align,
    val blocks: List<Block>,
)

/** All names in this block and the ones inside it. */
internal fun Block.allAnchors(): List<String> = anchors + children().flatMap { it.allAnchors() }

private fun Block.children(): List<Block> = when (this) {
    is Block.Quote -> blocks
    is Block.Alert -> blocks
    is Block.Items -> items.flatMap { it.blocks }
    is Block.Definitions -> entries.flatMap { it.term + it.descriptions.flatten() }
    is Block.Table -> table.rows.slice(rows).flatMap { row -> row.cells.flatMap { it.blocks } }
    is Block.Details -> summary + blocks
    is Block.QuotedEmail -> blocks
    is Block.Footnotes -> listOf(notes)
    is Block.Paragraph, is Block.Heading, is Block.Code, is Block.Video, is Block.Drawing,
    is Block.SuggestedChange, is Block.Snippet, Block.Rule,
    -> emptyList()
}
