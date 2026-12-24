package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.HtmlParser
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import io.github.kuucheen.bettergithub.core.markup.html.Section
import io.github.kuucheen.bettergithub.core.markup.html.TextPart
import io.github.kuucheen.bettergithub.core.markup.html.toSections

/** HTML from GitHub that was prepared for drawing. Get one with [rememberHtmlDocument]. */
@Immutable
class HtmlDocument internal constructor(internal val sections: List<Section>) {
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

    internal companion object {
        fun parse(html: String, links: LinkResolver) = HtmlDocument(HtmlParser(links).parse(html).toSections())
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
