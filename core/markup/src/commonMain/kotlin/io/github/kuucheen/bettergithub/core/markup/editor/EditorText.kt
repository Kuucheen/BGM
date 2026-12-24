package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.ui.text.TextRange

/** Markdown and what is selected in it. Every change returns a new one, with the selection where typing should go on. */
internal data class EditorText(val text: String, val selection: TextRange = TextRange(text.length)) {
    val start: Int get() = selection.min
    val end: Int get() = selection.max
    val selected: String get() = text.substring(start, end)

    /** Puts [insert] in place of [from] until [to] and selects [select], counted from the start of [insert]. */
    fun replace(from: Int, to: Int, insert: String, select: TextRange = TextRange(insert.length)) =
        EditorText(text.replaceRange(from, to, insert), TextRange(from + select.start, from + select.end))
}

/** Bold, italic and the like: puts [marker] around the selection or the word at the cursor, or takes it away again. */
internal fun EditorText.toggleAround(marker: String): EditorText {
    val target = if (selection.collapsed) wordAtCursor() else trimmedSelection()
    val from = target.min
    val to = target.max
    val content = text.substring(from, to)
    val size = marker.length
    return when {
        text.hasMarker(marker, from - size) && text.hasMarker(marker, to) -> replace(from - size, to + size, content, content.whole())
        content.length > 2 * size && content.startsWith(marker) && content.endsWith(marker) ->
            content.substring(size, content.length - size).let { replace(from, to, it, it.whole()) }
        else -> replace(from, to, marker + content + marker, TextRange(size, size + content.length))
    }
}

/** Code in a line, or a block for several lines. */
internal fun EditorText.toggleCode(): EditorText =
    if ('\n' in selected) insertBlock("```\n$selected\n```", TextRange(3)) else toggleAround("`")

/** Makes the selection the text of a link, or its address if it looks like one. */
internal fun EditorText.insertLink(): EditorText {
    val content = selected
    if (content.startsWith("https://") || content.startsWith("http://")) return replace(start, end, "[]($content)", TextRange(1))
    val target = if (selection.collapsed) wordAtCursor() else selection
    val label = text.substring(target.min, target.max)
    val address = TextRange(label.length + 3, label.length + 3 + URL.length)
    return replace(target.min, target.max, "[$label]($URL)", if (label.isEmpty()) TextRange(1) else address)
}

internal fun EditorText.insertImage(): EditorText {
    val addressAt = selected.length + "![](".length
    return replace(start, end, "![$selected]($URL)", TextRange(addressAt, addressAt + URL.length))
}

/** Starts a mention or reference, which opens the suggestions. */
internal fun EditorText.insertTrigger(trigger: Char): EditorText {
    val needsSpace = start > 0 && !text[start - 1].isWhitespace() && text[start - 1] !in "(["
    return replace(start, end, if (needsSpace) " $trigger" else "$trigger")
}

/** A suggested change that starts out as [lines], the ones the comment is about. */
internal fun EditorText.insertSuggestion(lines: String): EditorText {
    val fence = generateSequence("```") { "$it`" }.first { it !in lines }
    return insertBlock("${fence}suggestion\n$lines\n$fence", TextRange(fence.length + 11, fence.length + 11 + lines.length))
}

/** Puts [reply] at the cursor. */
internal fun EditorText.insertText(reply: String): EditorText = replace(start, end, reply)

/** Adds something that needs lines of its own. */
private fun EditorText.insertBlock(block: String, select: TextRange): EditorText {
    val before = if (start == 0 || text[start - 1] == '\n') "" else "\n"
    val after = if (end == text.length || text[end] == '\n') "" else "\n"
    return replace(start, end, before + block + after, TextRange(before.length + select.start, before.length + select.end))
}

private fun EditorText.wordAtCursor(): TextRange {
    var from = start
    var to = start
    while (from > 0 && text[from - 1].isLetterOrDigit()) from--
    while (to < text.length && text[to].isLetterOrDigit()) to++
    return TextRange(from, to)
}

/** Markdown ignores markers next to white space. */
private fun EditorText.trimmedSelection(): TextRange {
    if (selected.isBlank()) return selection
    return TextRange(start + selected.length - selected.trimStart().length, end - (selected.length - selected.trimEnd().length))
}

/** Whether [marker] is at [position], and not just a part of a longer one: `*` isn't in `**`. */
private fun String.hasMarker(marker: String, position: Int): Boolean {
    if (position < 0 || !startsWith(marker, position)) return false
    val char = marker[0]
    var count = 0
    var index = position
    while (index < length && this[index] == char) index++.also { count++ }
    index = position - 1
    while (index >= 0 && this[index] == char) index--.also { count++ }
    return count == marker.length || count == 3
}

private fun String.whole() = TextRange(0, length)

private const val URL = "url"
