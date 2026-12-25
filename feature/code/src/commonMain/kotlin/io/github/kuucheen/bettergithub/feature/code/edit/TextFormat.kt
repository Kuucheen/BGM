package io.github.kuucheen.bettergithub.feature.code.edit

private const val BYTE_ORDER_MARK = "\uFEFF"

/** What editors don't show about the text of a file, but must not change either: the byte order mark and the line endings. */
class TextFormat(stored: String) {
    private val mark = if (stored.startsWith(BYTE_ORDER_MARK)) BYTE_ORDER_MARK else ""
    private val endings: List<String> = stored.indices.filter { stored[it] == '\n' }.map { if (it > 0 && stored[it - 1] == '\r') "\r\n" else "\n" }

    /** What new lines end with. */
    private val usualEnding = if (endings.count { it == "\r\n" } * 2 > endings.size) "\r\n" else "\n"

    /** The text for the editor, where all lines end with `\n`. */
    val text: String = stored.removePrefix(mark).replace("\r\n", "\n")

    /** Turns text from the editor back into the format of the file. Lines nobody changed keep their endings. */
    fun apply(edited: String): String {
        val lines = edited.replace("\r\n", "\n")
        return mark + if (endings.all { it == usualEnding }) lines.replace("\n", usualEnding) else withOldEndings(lines)
    }

    private fun withOldEndings(edited: String): String = buildString {
        var line = 0
        diffSteps(splitLines(text), splitLines(edited)).forEach { step ->
            if (step.sign != '-') {
                append(step.line.removeSuffix("$NO_NEWLINE"))
                if (!step.line.endsWith(NO_NEWLINE)) append(if (step.sign == ' ') endings[line] else usualEnding)
            }
            if (step.sign != '+') line++
        }
    }
}
