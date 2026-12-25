package io.github.kuucheen.bettergithub.feature.search.results

/** Text around matches, as GitHub returns it. [highlights] are positions in [text]. */
data class HighlightedText(val text: String, val highlights: List<IntRange>)

/** A line of a fragment. [offset] counts from the first line of the fragment. */
data class FragmentLine(val offset: Int, val text: String, val highlights: List<IntRange>)

private const val TAB = "    "

/** The up to [max] lines around the first match, moved to the left as far as possible. */
fun HighlightedText.toLines(max: Int = 6): List<FragmentLine> {
    var start = 0
    val lines = text.split('\n').mapIndexed { index, line ->
        val inLine = highlights.mapNotNull { range ->
            val first = maxOf(range.first - start, 0)
            val last = minOf(range.last - start, line.lastIndex)
            if (first <= last) first..last else null
        }
        start += line.length + 1
        FragmentLine(index, line.trimEnd('\r'), inLine).withoutTabs()
    }
    val firstMatch = lines.indexOfFirst { it.highlights.isNotEmpty() }.coerceAtLeast(0)
    val from = (firstMatch - 2).coerceAtMost(lines.size - max).coerceAtLeast(0)
    val visible = lines.drop(from).take(max).dropWhile { it.text.isBlank() }.dropLastWhile { it.text.isBlank() }
    // The first line often starts in the middle, so it says nothing about the indentation of the others.
    val indentation = visible.filter { it.text.isNotBlank() && it.offset > 0 }.minOfOrNull { line -> line.text.indexOfFirst { it != ' ' } } ?: 0
    return visible.map { it.movedLeft(indentation) }
}

/** The text without line breaks and the gaps that indentation leaves. */
fun HighlightedText.inOneLine(): HighlightedText {
    val line = StringBuilder()
    val positions = text.map { char ->
        val position = line.length
        if (!char.isWhitespace()) line.append(char) else if (line.isNotEmpty() && line.last() != ' ') line.append(' ')
        position
    }
    fun moved(index: Int) = positions.getOrElse(index.coerceAtLeast(0)) { line.length }
    // GitHub sometimes sends highlights that end before they start.
    return HighlightedText(line.toString(), highlights.filterNot { it.isEmpty() }.map { moved(it.first) until moved(it.last + 1) })
}

/** The number of the line [fragment] starts at in [content], or null when the file has changed since. */
fun firstLineOf(content: String, fragment: String): Int? {
    val index = content.indexOf(fragment)
    return if (index < 0) null else content.substring(0, index).count { it == '\n' } + 1
}

private fun FragmentLine.withoutTabs(): FragmentLine {
    if ('\t' !in text) return this
    fun moved(index: Int) = index + text.take(index).count { it == '\t' } * (TAB.length - 1)
    return copy(text = text.replace("\t", TAB), highlights = highlights.map { moved(it.first)..moved(it.last) })
}

private fun FragmentLine.movedLeft(columns: Int): FragmentLine {
    val removed = minOf(columns, text.length - text.trimStart(' ').length)
    return copy(text = text.drop(removed), highlights = highlights.map { it.first - removed..it.last - removed })
}
