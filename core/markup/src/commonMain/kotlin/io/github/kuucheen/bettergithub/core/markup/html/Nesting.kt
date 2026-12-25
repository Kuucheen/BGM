package io.github.kuucheen.bettergithub.core.markup.html

import com.fleeksoft.ksoup.nodes.Element

private const val MAX_DEPTH = 80

/** With more, nothing would be left of the width of a phone. */
private const val MAX_INDENTATION = 10

/** Every table measures its cells several times, so the time for tables within tables multiplies. */
private const val MAX_TABLES = 3

private val indentingTags = setOf("li", "blockquote", "dd", "td", "th", "details")

/** Leaves only the text of what is nested too deeply to be shown. Hostile pages could freeze or crash the app otherwise. */
internal fun Element.flattenDeepParts() {
    val waiting = ArrayDeque(listOf(NestedElement(this, depth = 0, indentation = 0, tables = 0)))
    while (waiting.isNotEmpty()) {
        val nested = waiting.removeLast()
        if (nested.isTooDeep) nested.element.text(nested.element.wholeText()) else waiting += nested.children()
    }
}

private class NestedElement(val element: Element, val depth: Int, val indentation: Int, val tables: Int) {
    val isTooDeep: Boolean get() = depth >= MAX_DEPTH || indentation >= MAX_INDENTATION || tables > MAX_TABLES

    fun children(): List<NestedElement> = element.children().map { child ->
        val tag = child.normalName()
        NestedElement(
            element = child,
            depth = depth + 1,
            indentation = if (tag in indentingTags) indentation + 1 else indentation,
            tables = if (tag == "table") tables + 1 else tables,
        )
    }
}
