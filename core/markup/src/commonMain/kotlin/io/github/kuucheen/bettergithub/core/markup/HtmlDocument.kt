package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.HtmlParser
import io.github.kuucheen.bettergithub.core.markup.html.HtmlTable
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import io.github.kuucheen.bettergithub.core.markup.html.Section
import io.github.kuucheen.bettergithub.core.markup.html.TextPart
import io.github.kuucheen.bettergithub.core.markup.html.toSections
import io.github.kuucheen.bettergithub.core.markup.render.TableState

/** HTML from GitHub that was prepared for drawing. Get one with [rememberHtmlDocument]. */
@Immutable
class HtmlDocument internal constructor(internal val sections: List<Section>, internal val links: LinkResolver) {
    /** Size of every image that was loaded, by address, so that text doesn't jump when it is shown again. */
    internal val imageSizes = mutableStateMapOf<String, Size>()

    private val tables = mutableMapOf<Pair<HtmlTable, Density>, TableState>()

    /** The page on github.com that shows this document or its repository. */
    internal val pageUrl: String? get() = links.folderUrl()


    /** The headings in order, for a table of contents. */
    val headings: List<HtmlHeading> = sections.mapIndexedNotNull { position, section ->
        (section.block as? Block.Heading)?.let { heading ->
            HtmlHeading(heading.parts.joinToString(" ") { it.plainText }.trim(), heading.level, heading.anchors.firstOrNull(), position)
        }
    }.filter { it.text.isNotEmpty() }

    /** How many entries [gitHubHtml] adds to a list. */
    val size: Int get() = sections.size

    /** The entry that a link to `#name` leads to, counted like [HtmlHeading.position]. */
    fun positionOf(anchor: String): Int? {
        val name = LinkResolver.anchorName(anchor)
        return sections.indexOfFirst { name in it.anchors }.takeIf { it >= 0 }
    }

    internal fun tableState(table: HtmlTable, density: Density): TableState =
        tables.getOrPut(table to density) { TableState(table.columnCount) }

    internal companion object {
        fun parse(html: String, links: LinkResolver) = HtmlDocument(HtmlParser(links).parse(html).toSections(), links)
    }
}

/**
 * A heading of an [HtmlDocument]. [position] is its place among the entries that [gitHubHtml] adds to a list, so a table of
 * contents can call `listState.animateScrollToItem(entriesBefore + heading.position)`.
 */
@Immutable
data class HtmlHeading(val text: String, val level: Int, val anchor: String?, val position: Int)

private val TextPart.plainText: String
    get() = when (this) {
        is TextPart.Words -> text.plainText
        is TextPart.Images -> images.joinToString(" ") { it.alt }
    }
