package io.github.kuucheen.bettergithub.feature.pulls.review

import kotlinx.coroutines.flow.drop

private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})\s*suggestion\s*$""", RegexOption.IGNORE_CASE)

/** The texts of all suggested changes in a comment. An empty one means that the lines should be deleted. */
fun suggestionsIn(markdown: String): List<String> {
    val suggestions = mutableListOf<String>()
    var fence: String? = null
    val lines = mutableListOf<String>()
    markdown.lineSequence().map { it.removeSuffix("\r") }.forEach { line ->
        val open = fence
        when {
            open == null -> FENCE.find(line)?.let { fence = it.groupValues[1] }
            line.trim().let { it.length >= open.length && it.all { char -> char == open[0] } } -> {
                suggestions += lines.joinToString("\n")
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
    val lineBreak = if ("\r\n" in content) "\r\n" else "\n"
    val old = content.split(lineBreak)
    if (lines.first < 1 || lines.last > old.size) return null
    val new = if (replacement.isEmpty()) emptyList() else replacement.split("\n")
    return (old.take(lines.first - 1) + new + old.drop(lines.last)).joinToString(lineBreak)
}
