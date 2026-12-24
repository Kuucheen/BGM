package io.github.kuucheen.bettergithub.core.code

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import io.github.kuucheen.bettergithub.core.code.syntax.Grammar
import io.github.kuucheen.bettergithub.core.code.syntax.Language
import io.github.kuucheen.bettergithub.core.code.syntax.Languages
import io.github.kuucheen.bettergithub.core.code.syntax.Scanner
import io.github.kuucheen.bettergithub.core.code.syntax.TokenList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val TAB_SIZE = 4

/** Laying out more characters at once is slow, so longer lines are shown in parts. */
internal const val MAX_ROW_LENGTH = 1_000

/** A source file that knows where its lines are. Lines of minified files take up several rows. */
internal class CodeDocument(val text: String) {
    private var rowStarts = IntArray(64)
    private var rowLines = IntArray(64)

    var rowCount = 0
        private set

    var lineCount = 0
        private set

    /** The width of the widest row in characters. */
    var columns = 0
        private set

    init {
        var start = 0
        while (start < text.length) {
            val lineEnd = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            lineCount++
            addRows(start, lineEnd)
            start = lineEnd + 1
        }
    }

    private fun addRows(start: Int, end: Int) {
        var from = start
        do {
            if (rowCount == rowStarts.size) {
                rowStarts = rowStarts.copyOf(rowCount * 2)
                rowLines = rowLines.copyOf(rowCount * 2)
            }
            rowStarts[rowCount] = from
            rowLines[rowCount] = lineCount
            rowCount++
            val to = if (end - from > MAX_ROW_LENGTH) from + MAX_ROW_LENGTH else end
            columns = maxOf(columns, columnsOf(text, from, to))
            from = to
        } while (from < end)
    }

    /** The number of the line that a row shows, starting with 1. */
    fun lineOf(row: Int): Int = rowLines[row]

    fun isLineStart(row: Int): Boolean = row == 0 || rowLines[row - 1] != rowLines[row]

    fun startOf(row: Int): Int = rowStarts[row]

    /** The end of a row without the line break. */
    fun endOf(row: Int): Int {
        val next = if (row + 1 < rowCount) rowStarts[row + 1] else text.length + if (text.endsWith('\n')) 0 else 1
        val isLineEnd = row + 1 == rowCount || rowLines[row + 1] != rowLines[row]
        if (!isLineEnd) return next
        val end = next - 1
        return if (end > rowStarts[row] && text[end - 1] == '\r') end - 1 else end
    }

    /** The row that shows a [column] of a line. Lines behind the end lead to the last row. */
    fun rowOf(line: Int, column: Int = 0): Int {
        var low = 0
        var high = rowCount
        while (low < high) {
            val middle = (low + high) ushr 1
            if (rowLines[middle] >= line) high = middle else low = middle + 1
        }
        return (low + column / MAX_ROW_LENGTH).coerceIn(0, (rowCount - 1).coerceAtLeast(0))
    }

    /** The text of some lines, for copying them. */
    fun textOf(lines: IntRange): String {
        if (rowCount == 0 || lines.isEmpty() || lines.first > lineCount) return ""
        val lastRow = if (lines.last >= lineCount) rowCount - 1 else rowOf(lines.last + 1) - 1
        return text.substring(rowStarts[rowOf(lines.first)], endOf(lastRow))
    }
}

/** The text of the [lines] of a file, which are counted from 1. */
fun linesOf(code: String, lines: IntRange): String = CodeDocument(code).textOf(lines)

/** How many columns of a monospaced font the text between [start] and [end] takes up. */
internal fun columnsOf(text: String, start: Int, end: Int): Int {
    var columns = 0
    for (index in start until end) {
        val char = text[index]
        columns += when {
            char == '\t' -> TAB_SIZE - columns % TAB_SIZE
            char.isWide() -> 2
            else -> 1
        }
    }
    return columns
}

/** Chinese, Japanese and Korean characters are about as wide as two others. */
private fun Char.isWide() = this >= '\u1100' && wideCharacters.any { this in it }

private val wideCharacters = listOf(
    '\u1100'..'\u115f', '\u2e80'..'\ua4cf', '\uac00'..'\ud7a3', '\uf900'..'\ufaff', '\ufe30'..'\ufe6f', '\uff00'..'\uff60',
)

/** Finds the tokens in the background. The value is null until then, or if the language isn't known. */
@Composable
internal fun rememberTokens(text: String, language: () -> Language?): State<TokenList?> =
    produceState<TokenList?>(null, text) {
        value = null
        value = withContext(Dispatchers.Default) { language()?.let { tokensOf(text, it.grammar) } }
    }

internal fun tokensOf(text: String, grammar: Grammar): TokenList {
    val tokens = TokenList()
    grammar.tokenize(Scanner(text, 0, text.length, tokens))
    return tokens
}

internal fun languageOfFile(path: String, text: String) = Languages.ofFile(path, text.take(200).substringBefore('\n').trim())
