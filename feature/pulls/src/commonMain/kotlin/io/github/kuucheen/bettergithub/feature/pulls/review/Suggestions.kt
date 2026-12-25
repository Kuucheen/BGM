package io.github.kuucheen.bettergithub.feature.pulls.review

import kotlinx.coroutines.flow.drop

private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})([^`]*)$""")

/** The texts of all suggested changes in a comment. An empty one means that the lines should be deleted. */
fun suggestionsIn(markdown: String): List<String> {
    val suggestions = mutableListOf<String>()
    var fence: String? = null
    // Suggestions can also be quoted inside of other code blocks, where they are only text.
    var isSuggestion = false
    val lines = mutableListOf<String>()
    markdown.lineSequence().map { it.removeSuffix("\r") }.forEach { line ->
        val open = fence
        when {
            open == null -> FENCE.find(line)?.let {
                fence = it.groupValues[1]
                isSuggestion = it.groupValues[2].trim().equals("suggestion", ignoreCase = true)
            }
            line.trim().let { it.length >= open.length && it.all { char -> char == open[0] } } -> {
                if (isSuggestion) suggestions += lines.joinToString("\n")
                lines.clear()
                fence = null
            }
            else -> lines += line
        }
    }
    return suggestions
}

/** Replaces the [lines] of [content], counted from 1, and keeps its kind of line breaks. Null when they don't exist. */
fun applySuggestion(content: String, lines: IntRange, replacement: String): String? {
    // Files can mix both kinds of line breaks, so a carriage return is treated as a part of its line.
    val old = content.split("\n")
    if (lines.first < 1 || lines.last > old.size) return null
    val isLastLine = lines.last == old.size
    val hasReturn = old[if (isLastLine) 0 else lines.last - 1].endsWith('\r')
    val new = if (replacement.isEmpty()) emptyList() else replacement.split("\n")
    val inserted = new.mapIndexed { index, line -> if (hasReturn && !(isLastLine && index == new.lastIndex)) line + "\r" else line }
    return (old.take(lines.first - 1) + inserted + old.drop(lines.last)).joinToString("\n")
}
