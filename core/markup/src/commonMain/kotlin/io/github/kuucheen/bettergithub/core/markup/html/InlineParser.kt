package io.github.kuucheen.bettergithub.core.markup.html

import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode

/** Elements that never show anything, such as GitHub's own buttons and the text it adds for screen readers. */
private val invisibleTags = setOf(
    "svg", "script", "style", "template", "clipboard-copy", "tool-tip", "input",
    "source", "track", "iframe", "object", "summary-icon", "rp",
)

internal fun Element.isInvisible(): Boolean =
    normalName() in invisibleTags || hasAttr("hidden") || hasClass("sr-only") || hasClass("anchor") || hasClass("email-hidden-toggle")

/** Reads text, styles, links and images. Reports the names other links can point to with [onAnchor], and all images with [onImage]. */
internal class InlineParser(
    private val links: LinkResolver,
    private val onAnchor: (String) -> Unit,
    private val onImage: (InlineImage) -> Unit,
) {
    /**
     * [styles] and [link] come from elements around the paragraph. With [preserveSpace], line breaks and spaces are kept,
     * as in code.
     */
    fun parse(nodes: List<Node>, styles: List<InlineStyle> = emptyList(), link: String? = null, preserveSpace: Boolean = false): RichText {
        val builder = RichTextBuilder(preserveSpace)
        builder.styled(styles) { nodes.forEach { builder.add(it, link) } }
        return builder.build()
    }

    /** Reads highlighted code. */
    fun parseCode(element: Element): RichText {
        val builder = RichTextBuilder(preserveSpace = true)
        element.childNodes().forEach { builder.addCode(it, emptySet()) }
        val code = builder.build()
        return if (code.text.endsWith("\n")) code.slice(0, code.text.trimEnd('\n').length) else code
    }

    private fun RichTextBuilder.styled(styles: List<InlineStyle>, content: () -> Unit) {
        if (styles.isEmpty()) content() else styled(styles.first()) { styled(styles.drop(1), content) }
    }

    private fun RichTextBuilder.add(node: Node, link: String?) {
        when (node) {
            is TextNode -> append(node.getWholeText())
            is Element -> if (!node.isInvisible()) addElement(node, link)
        }
    }

    private fun RichTextBuilder.addChildren(element: Element, link: String?) = element.childNodes().forEach { add(it, link) }

    private fun RichTextBuilder.addElement(element: Element, link: String?) {
        element.anchorNames().forEach(onAnchor)
        when (element.normalName()) {
            "br" -> lineBreak()
            "wbr" -> append("\u200B", preserveSpace = true)
            "img" -> imageOf(element, link)?.let { addImage(it) }
            "picture" -> pictureOf(element, link)?.let { addImage(it) }
            "a" -> addLink(element, link)
            "code" -> styled(InlineStyle.Code) { element.childNodes().forEach { addCode(it, emptySet()) } }
            "math-renderer" -> styled(InlineStyle.Math) { append(formula(element)) }
            "q" -> {
                append("“")
                addChildren(element, link)
                append("”")
            }
            "rt" -> {
                append("(")
                addChildren(element, link)
                append(")")
            }
            else -> {
                val swatch = swatchOf(element)
                val style = styleOf(element.normalName())
                when {
                    swatch != null -> append(swatch)
                    style != null -> styled(style) { addChildren(element, link) }
                    else -> addChildren(element, link)
                }
            }
        }
    }

    private fun RichTextBuilder.addLink(element: Element, outerLink: String?) {
        if (!element.hasAttr("href")) return addChildren(element, outerLink)
        val href = links.link(element.attr("href"))
        val isMention = element.hasClass("user-mention") || element.hasClass("team-mention")
        styled(if (isMention) InlineStyle.Mention(href) else InlineStyle.Link(href)) {
            if (element.hasAttr("data-footnote-ref")) {
                append("[")
                addChildren(element, href)
                append("]")
            } else {
                addChildren(element, href)
            }
        }
    }

    private fun RichTextBuilder.addCode(node: Node, enclosing: Set<String>) {
        when (node) {
            is TextNode -> append(node.getWholeText(), preserveSpace = true)
            is Element -> {
                val classes = node.classNames()
                val style = when {
                    "x" in classes -> InlineStyle.ChangedWord
                    node.normalName() == "a" -> InlineStyle.Link(links.link(node.attr("href")))
                    else -> styleOf(node.normalName())
                }
                val syntax = syntaxToken(classes, enclosing)?.let { InlineStyle.Syntax(it) }
                val swatch = swatchOf(node)
                when {
                    swatch != null -> append(swatch)
                    node.normalName() == "br" -> lineBreak()
                    node.normalName() == "img" -> imageOf(node, null)?.let { addImage(it) }
                    !node.isInvisible() -> styled(listOfNotNull(syntax, style)) {
                        node.childNodes().forEach { addCode(it, enclosing + classes) }
                    }
                }
            }
        }
    }

    private fun RichTextBuilder.addImage(image: InlineImage) {
        onImage(image)
        append(image)
    }

    private fun swatchOf(element: Element): ColorSwatch? {
        if (element.normalName() != "span" || !element.hasClass("circle")) return null
        return parseCssColor(element.attr("style").substringAfter("background-color:", "").substringBefore(';'))?.let(::ColorSwatch)
    }

    private fun imageOf(element: Element, link: String?): InlineImage? {
        val source = element.attr("src").ifEmpty { return null }
        val url = links.image(source)
        return InlineImage(
            // An old way to choose images by theme, from before GitHub supported the picture element.
            lightUrl = url.takeUnless { source.endsWith("#gh-dark-mode-only") },
            darkUrl = url.takeUnless { source.endsWith("#gh-light-mode-only") },
            alt = element.attr("alt"),
            width = imageLength(element.styleValue("width")) ?: imageLength(element.attr("width")),
            height = imageLength(element.styleValue("height")) ?: imageLength(element.attr("height")),
            // GitHub links every image to itself, which here means showing it in full.
            link = link?.takeUnless { links.image(it) == url },
            float = when (element.attr("align")) {
                "left" -> Align.Start
                "right" -> Align.End
                else -> null
            },
            isEmoji = element.hasClass("emoji"),
        )
    }

    private fun pictureOf(element: Element, link: String?): InlineImage? {
        val image = element.selectFirst("img")?.let { imageOf(it, link) } ?: return null
        fun source(scheme: String) = element.children()
            .firstOrNull { it.normalName() == "source" && scheme in it.attr("media") }
            ?.attr("srcset")?.trim()?.substringBefore(' ')?.trimEnd(',')?.ifEmpty { null }?.let(links::image)
        return image.copy(lightUrl = source("light") ?: image.lightUrl, darkUrl = source("dark") ?: image.darkUrl)
    }

    private fun Element.styleValue(name: String): String =
        attr("style").split(';').firstOrNull { it.substringBefore(':').trim() == name }?.substringAfter(':').orEmpty()

    private fun imageLength(value: String): ImageLength? {
        val number = value.trim().removeSuffix("%").removeSuffix("px").trim().toFloatOrNull()?.takeIf { it > 0 } ?: return null
        return if (value.trim().endsWith("%")) ImageLength.Fraction((number / 100f).coerceAtMost(1f)) else ImageLength.Pixels(number.coerceAtMost(LONGEST_SIDE))
    }

    private fun styleOf(tag: String): InlineStyle? = when (tag) {
        "b", "strong" -> InlineStyle.Bold
        "i", "em", "cite", "dfn", "var" -> InlineStyle.Italic
        "s", "strike", "del" -> InlineStyle.Strikethrough
        "u", "ins" -> InlineStyle.Underline
        "kbd" -> InlineStyle.Keyboard
        "sub" -> InlineStyle.Subscript
        "sup" -> InlineStyle.Superscript
        "mark" -> InlineStyle.Highlight
        "small" -> InlineStyle.Small
        "tt", "samp" -> InlineStyle.Monospace
        else -> null
    }
}

/** Anything longer is a mistake or a trick, and can't be laid out. */
private const val LONGEST_SIDE = 10_000f

/** The TeX source of a formula without the dollar signs or backticks around it. */
internal fun formula(element: Element): String = element.wholeText().trim().trim('$', '`').trim()

internal fun Element.anchorNames(): List<String> =
    listOf(attr("id"), attr("name")).filter { it.isNotEmpty() }.map(LinkResolver::anchorName).distinct()
