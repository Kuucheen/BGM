package io.github.kuucheen.bettergithub.feature.code.file

/** Reads comma or tab separated values, including quoted ones that contain separators and line breaks. */
fun parseCsv(text: String, separator: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val value = StringBuilder()
    var quoted = false
    var index = 0
    fun endValue() {
        row += value.toString()
        value.clear()
    }
    fun endRow() {
        endValue()
        if (row.size > 1 || row[0].isNotEmpty()) rows += row
        row = mutableListOf()
    }
    while (index < text.length) {
        val char = text[index]
        when {
            quoted && char == '"' && text.getOrNull(index + 1) == '"' -> {
                value.append('"')
                index++
            }
            char == '"' && (quoted || value.isEmpty()) -> quoted = !quoted
            quoted -> value.append(char)
            char == separator -> endValue()
            char == '\n' -> endRow()
            char != '\r' -> value.append(char)
        }
        index++
    }
    if (value.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}
