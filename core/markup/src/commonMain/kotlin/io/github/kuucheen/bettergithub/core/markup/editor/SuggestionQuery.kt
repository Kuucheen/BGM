package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.runtime.Immutable

internal enum class SuggestionKind(val trigger: Char) { People('@'), Issues('#'), Emoji(':') }

/** What is being typed after an `@`, `#` or `:`. [start] is the position of that character. */
@Immutable
internal data class SuggestionQuery(val kind: SuggestionKind, val start: Int, val text: String)

/** The mention, reference or emoji the cursor is in, if any. */
internal fun EditorText.suggestionQuery(): SuggestionQuery? {
    if (!selection.collapsed) return null
    var position = start
    while (position > 0 && text[position - 1].isPartOfWord()) position--
    if (position == 0) return null
    val kind = SuggestionKind.entries.firstOrNull { it.trigger == text[position - 1] } ?: return null
    val triggerAt = position - 1
    val typed = text.substring(position, start)
    return when {
        triggerAt > 0 && !text[triggerAt - 1].isWhitespace() && text[triggerAt - 1] !in "([{\"'*_~" -> null
        kind == SuggestionKind.Emoji && !typed.couldBeEmoji() -> null
        isInsideCode() || isInsideInlineCode(triggerAt) -> null
        else -> SuggestionQuery(kind, triggerAt, typed)
    }
}

/** Writes [insert] instead of what was typed for [query]. */
internal fun EditorText.accept(query: SuggestionQuery, insert: String): EditorText {
    val hasSpace = text.getOrNull(start)?.isWhitespace() == true
    return replace(query.start, start, if (hasSpace) insert else "$insert ")
}

private fun EditorText.isInsideInlineCode(position: Int): Boolean {
    val lineStart = text.lastIndexOf('\n', position) + 1
    return position > lineStart && text.substring(lineStart, position).count { it == '`' } % 2 == 1
}

/** Times and the like shouldn't open anything. */
private fun String.couldBeEmoji() = length >= MIN_EMOJI_LENGTH && (any { it.isLetter() } || this == "+1" || this == "-1")

private fun Char.isPartOfWord() = isLetterOrDigit() || this in "-_+/"

private const val MIN_EMOJI_LENGTH = 2
