package io.github.kuucheen.bettergithub.core.markup.html

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node

private val blockTags = setOf(
    "address", "article", "aside", "blockquote", "center", "details", "div", "dl", "fieldset", "figcaption", "figure", "footer", "form",
    "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "main", "nav", "ol", "p", "pre", "section", "table", "ul", "video",
)
private val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")
private val listTags = setOf("ul", "ol")

/** What the elements around a block mean for it. */
private data class Context(
    val align: Align = Align.Start,
    val styles: List<InlineStyle> = emptyList(),
    val link: String? = null,
    val preserveSpace: Boolean = false,
    val listDepth: Int = 0,
)

/** Reads the HTML that GitHub makes from Markdown and other formats into [Block]s. Use a new instance for each document. */
internal class HtmlParser(private val links: LinkResolver) {
    private var taskCount = 0

    /** Names seen since the last block, which will point to the next one. */
    private val pendingAnchors = mutableListOf<String>()
    private val inline = InlineParser(links, onAnchor = { pendingAnchors += it }, onImage = { _images += it })
    private val _images = mutableListOf<InlineImage>()

    /** Every image that [parse] came across. */
    val images: List<InlineImage> get() = _images

    fun parse(html: String): List<Block> = 
        blocks(Ksoup.parseBodyFragment(html).body().apply { flattenDeepParts() }.childNodes(), Context())

    private fun blocks(nodes: List<Node>, context: Context, isTight: Boolean = true): List<Block> {
        val result = mutableListOf<Block>()
        val run = mutableListOf<Node>()
        fun flush() {
            if (run.isNotEmpty()) paragraph(run, context, isTight)?.let { result += it }
            run.clear()
        }
        nodes.forEach { node ->
            if (node is Element && node.takesFullWidth()) {
                flush()
                result += block(node, context)
            } else {
                run += node
            }
        }
        flush()
        return result
    }

    /** Links and emphasis can surround whole blocks, in which case they are treated as blocks too. */
    private fun Element.takesFullWidth(): Boolean =
        !isInvisible() &&
            (normalName() in blockTags || isDisplayMath() || (normalName() != "picture" && children().any { it.takesFullWidth() }))

    private fun Element.isDisplayMath() = normalName() == "math-renderer" && hasClass("js-display-math")

    private fun block(element: Element, context: Context): List<Block> {
        val tag = element.normalName()
        if (tag !in headingTags) pendingAnchors += element.anchorNames()
        val inner = context.copy(align = alignOf(element) ?: context.align)
        return when (tag) {
            "p" -> blocks(element.childNodes(), inner, isTight = false)
            in headingTags -> listOfNotNull(heading(element, inner))
            "ul", "ol" -> listOf(list(element, inner))
            "pre" -> listOf(code(element))
            "blockquote" -> listOf(Block.Quote(children(element, inner)))
            "table" -> listOfNotNull(TableParser { children(it, inner.copy(align = Align.Start)) }.parse(element)?.let { Block.Table(it) })
            "hr" -> listOf(Block.Rule)
            "dl" -> listOf(definitions(element, inner))
            "details" -> listOfNotNull(details(element, inner))
            "video" -> listOfNotNull(video(element, null))
            "center" -> children(element, inner.copy(align = Align.Center))
            "math-renderer" -> listOf(Block.Drawing("math", formula(element)))
            "div", "section" -> container(element, inner)
            "a" -> children(element, inner.withLink(element))
            "b", "strong" -> children(element, inner.copy(styles = inner.styles + InlineStyle.Bold))
            "i", "em" -> children(element, inner.copy(styles = inner.styles + InlineStyle.Italic))
            else -> children(element, inner)
        }
    }

    private fun children(element: Element, context: Context) = blocks(element.childNodes(), context)

    private fun Context.withLink(element: Element): Context {
        if (!element.hasAttr("href")) return this
        val href = links.link(element.attr("href"))
        return copy(styles = styles + InlineStyle.Link(href), link = href)
    }

    private fun alignOf(element: Element): Align? = when (element.attr("align").lowercase()) {
        "center", "middle" -> Align.Center
        "right" -> Align.End
        "left" -> Align.Start
        else -> null
    }

    private fun takeAnchors(): List<String> = pendingAnchors.toList().also { pendingAnchors.clear() }

    private fun parts(nodes: List<Node>, context: Context): List<TextPart> =
        inline.parse(nodes, context.styles, context.link, context.preserveSpace).toParts()

    private fun paragraph(nodes: List<Node>, context: Context, isTight: Boolean): Block.Paragraph? {
        val parts = parts(nodes, context)
        return if (parts.isEmpty()) null else Block.Paragraph(parts, context.align, isTight, takeAnchors())
    }

    private fun heading(element: Element, context: Context): Block.Heading? {
        pendingAnchors += element.anchorNames()
        // GitHub puts the name of the heading on a link next to it.
        element.nextElementSibling()?.takeIf { it.hasClass("anchor") }?.let { pendingAnchors += it.anchorNames() }
        element.children().filter { it.hasClass("anchor") }.forEach { pendingAnchors += it.anchorNames() }
        val parts = parts(element.childNodes(), context)
        return if (parts.isEmpty()) null else Block.Heading(element.normalName().last().digitToInt(), parts, context.align, takeAnchors())
    }

    private fun container(element: Element, context: Context): List<Block> = when {
        element.hasClass("markdown-alert") -> listOf(alert(element, context))
        element.hasClass("js-render-needs-enrichment") -> listOfNotNull(drawing(element))
        element.hasClass("js-suggested-changes-blob") -> listOf(CodeTables(inline).suggestedChange(element))
        element.selectFirst("> .blob-wrapper-embedded") != null -> listOf(CodeTables(inline).snippet(element, links))
        element.hasClass("footnotes") -> children(element, context).filterIsInstance<Block.Items>().map { Block.Footnotes(it) }
        element.hasClass("email-hidden-reply") ->
            listOf(children(element, context)).filter { it.isNotEmpty() }.map { Block.QuotedEmail(it) }
        element.classNames().any { it in plainTextClasses } -> children(element, context.copy(preserveSpace = true))
        else -> children(element, context)
    }

    private fun alert(element: Element, context: Context): Block.Alert {
        val kind = AlertKind.entries.firstOrNull { element.hasClass("markdown-alert-${it.name.lowercase()}") } ?: AlertKind.Note
        val title = element.children().firstOrNull { it.hasClass("markdown-alert-title") }
        val content = element.childNodes().filter { it !== title }
        return Block.Alert(kind, title?.text()?.ifBlank { null } ?: kind.name, blocks(content, context))
    }

    private fun drawing(element: Element): Block? {
        val source = element.selectFirst("pre")?.wholeText() ?: return null
        return Block.Drawing(element.attr("data-type").ifEmpty { "diagram" }, source.trim('\n'))
    }

    private fun code(element: Element) = Block.Code(inline.parseCode(element), element.wholeText().trimEnd('\n'), takeAnchors())

    private fun details(element: Element, context: Context): Block? {
        val summary = element.children().firstOrNull { it.normalName() == "summary" }
        val video = element.children().firstOrNull { it.normalName() == "video" }
        // This is how GitHub presents videos in comments.
        if (video != null && element.hasClass("details-reset")) return video(video, summary?.text())
        val anchors = takeAnchors()
        val title = summary?.let { children(it, context) }.orEmpty().ifEmpty {
            listOf(Block.Paragraph(listOf(TextPart.Words(RichText("Details"))), isTight = true))
        }
        val content = element.childNodes().filter { it !== summary }
        return Block.Details(title, blocks(content, context), element.hasAttr("open"), anchors)
    }

    private fun video(element: Element, name: String?): Block.Video? {
        val source = element.attr("src").ifEmpty { element.selectFirst("source")?.attr("src").orEmpty() }.ifEmpty { return null }
        val url = links.image(source)
        return Block.Video(url, name?.trim()?.ifEmpty { null } ?: url.substringBefore('?').substringAfterLast('/'))
    }

    private fun definitions(element: Element, context: Context): Block.Definitions {
        val entries = mutableListOf<Definition>()
        element.children().forEach { child ->
            val blocks = children(child, context)
            when (child.normalName()) {
                "dt" -> entries += Definition(blocks, emptyList())
                "dd" -> {
                    val last = entries.removeLastOrNull() ?: Definition(emptyList(), emptyList())
                    entries += Definition(last.term, last.descriptions + listOf(blocks))
                }
            }
        }
        return Block.Definitions(entries)
    }

    private fun list(element: Element, context: Context): Block.Items {
        val inner = context.copy(listDepth = context.listDepth + 1)
        var number = element.attr("start").toIntOrNull() ?: 1
        val items = mutableListOf<ListItem>()
        element.children().filterNot { it.isInvisible() }.forEach { child ->
            if (child.normalName() == "li") {
                child.attr("value").toIntOrNull()?.let { number = it }
                val marker = taskOf(child) ?: if (element.normalName() == "ol") {
                    ListMarker.Number(numberLabel(number++, element.attr("type"), context.listDepth))
                } else {
                    ListMarker.Bullet(context.listDepth)
                }
                pendingAnchors += child.anchorNames()
                items += ListItem(marker, children(child, inner))
            } else {
                // Lists directly inside lists aren't allowed, but browsers show them below the previous item.
                val previous = items.removeLastOrNull() ?: ListItem(ListMarker.Bullet(context.listDepth), emptyList())
                items += ListItem(previous.marker, previous.blocks + blocks(listOf(child), inner))
            }
        }
        return Block.Items(items, isLoose = element.children().any { item -> item.children().any { it.normalName() == "p" } })
    }

    private fun taskOf(item: Element): ListMarker.Task? {
        val candidates = item.children().takeWhile { it.normalName() !in listTags }.flatMap { listOf(it) + it.children() }
        val checkbox = candidates.firstOrNull { it.normalName() == "input" && it.attr("type") == "checkbox" } ?: return null
        return ListMarker.Task(taskCount++, checkbox.hasAttr("checked"))
    }

    private companion object {
        /** Parts of emails, in which line breaks count. */
        val plainTextClasses = setOf("email-fragment", "email-quoted-reply", "email-signature-reply")
    }
}
