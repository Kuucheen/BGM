package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.ui.text.TextRange

/** What Markdown puts in front of lines. */
internal enum class LinePrefix {
    Heading, Quote, Bullets, Numbers, Tasks;

    fun at(line: Int): String = when (this) {
        Heading -> "### "
        Quote -> "> "
        Bullets -> "- "
        Numbers -> "${line + 1}. "
        Tasks -> "- [ ] "
    }
}

private val headingPrefix = Regex("""^#{1,6}\s+""")
private val quotePrefix = Regex("""^>\s?""")
private val taskPrefix = Regex("""^\s*[-*+]\s+\[[ xX]]\s+""")
private val bulletPrefix = Regex("""^\s*[-*+]\s+(?!\[[ xX]]\s)""")
private val numberPrefix = Regex("""^\s*\d+[.)]\s+""")
private val anyListPrefix = Regex("""^(\s*)(?:[-*+]\s+(?:\[[ xX]]\s+)?|\d+[.)]\s+)""")

private val LinePrefix.pattern: Regex
    get() = when (this) {
        LinePrefix.Heading -> headingPrefix
        LinePrefix.Quote -> quotePrefix
        LinePrefix.Bullets -> bulletPrefix
        LinePrefix.Numbers -> numberPrefix
        LinePrefix.Tasks -> taskPrefix
    }

/** Adds [prefix] to every selected line, in place of another kind of list, or removes it if all lines have it. */
internal fun EditorText.toggleLines(prefix: LinePrefix): EditorText {
    val from = text.lastIndexOf('\n', start - 1) + 1
    val to = text.indexOf('\n', end).let { if (it < 0) text.length else it }
    val lines = text.substring(from, to).split("\n")
    // Empty lines between paragraphs only matter when there is nothing else.
    val relevant = lines.filter { it.isNotBlank() }.ifEmpty { lines }
    val isRemoving = relevant.all { prefix.pattern.containsMatchIn(it) }
    var count = 0
    val changed = lines.map { line ->
        when {
            isRemoving -> prefix.pattern.replace(line, "")
            line.isBlank() && lines.size > 1 && prefix != LinePrefix.Quote -> line
            prefix.isList -> anyListPrefix.find(line).let { old ->
                old?.groupValues?.get(1).orEmpty() + prefix.at(count++) + line.substring(old?.value?.length ?: 0)
            }
            prefix == LinePrefix.Heading -> prefix.at(0) + headingPrefix.replace(line, "")
            else -> prefix.at(0) + line
        }
    }
    val result = changed.joinToString("\n")
    if (lines.size > 1) return replace(from, to, result, TextRange(0, result.length))
    val shift = result.length - (to - from)
    return replace(from, to, result, TextRange((start - from + shift).coerceAtLeast(0), (end - from + shift).coerceAtLeast(0)))
}

private val LinePrefix.isList get() = this == LinePrefix.Bullets || this == LinePrefix.Numbers || this == LinePrefix.Tasks

private val continued = Regex("""^((?:\s*>)*\s*)(?:([-*+])(\s+)(\[[ xX]]\s+)?|(\d+)([.)])(\s+))?""")

/**
 * What Enter does inside lists and quotes: the next line starts like the one before, and an item without text ends the list.
 * [this] is the text after the line break was typed and [before] the text until then. Returns null when nothing else happens.
 */
internal fun EditorText.continueLine(before: EditorText): EditorText? {
    val isEnter = selection.collapsed && start > 0 && text[start - 1] == '\n' &&
        text.length == before.text.length - before.selected.length + 1 && start == before.start + 1
    if (!isEnter || before.isInsideCode()) return null
    val lineStart = text.lastIndexOf('\n', start - 2) + 1
    val line = text.substring(lineStart, start - 1)
    val match = continued.find(line) ?: return null
    if (match.value.isBlank()) return null
    val (indent, bullet, gap, task, number, delimiter, numberGap) = match.destructured
    if (match.value.length == line.length) return replace(lineStart, start, "")
    val next = when {
        bullet.isNotEmpty() -> indent + bullet + gap + if (task.isEmpty()) "" else "[ ] "
        number.isNotEmpty() -> indent + ((number.toLongOrNull() ?: 0) + 1) + delimiter + numberGap
        else -> indent
    }
    return replace(start, start, next)
}

/** Whether the cursor is in a block between two lines of backticks. */
internal fun EditorText.isInsideCode(): Boolean =
    text.substring(0, start).split("\n").dropLast(1).count { it.trimStart().startsWith("```") || it.trimStart().startsWith("~~~") } % 2 == 1
