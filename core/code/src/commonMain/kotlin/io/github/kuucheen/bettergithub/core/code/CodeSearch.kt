package io.github.kuucheen.bettergithub.core.code

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A place where a text was found: between two columns of a [line]. Lines are counted from 1, columns from 0. */
@Immutable
data class CodeMatch(val line: Int, val start: Int, val end: Int)

private const val MAX_MATCHES = 10_000

/** Finds all places that contain [query], ignoring upper and lower case. */
fun findInCode(code: String, query: String): List<CodeMatch> = findInCode(code, query) { }

private inline fun findInCode(code: String, query: String, onLine: () -> Unit): List<CodeMatch> {
    val matches = ArrayList<CodeMatch>()
    if (query.isEmpty()) return matches
    var line = 1
    var lineStart = 0
    var index = code.indexOf(query, ignoreCase = true)
    while (index >= 0 && matches.size < MAX_MATCHES) {
        onLine()
        while (true) {
            val lineEnd = code.indexOf('\n', lineStart)
            if (lineEnd !in 0 until index) break
            line++
            lineStart = lineEnd + 1
        }
        matches += CodeMatch(line, index - lineStart, index - lineStart + query.length)
        index = code.indexOf(query, index + query.length, ignoreCase = true)
    }
    return matches
}

/** Like [findInCode], but in the background. The matches are those of the [CodeView] with the same `searchQuery`. */
@Composable
fun rememberCodeMatches(code: String, query: String): List<CodeMatch> {
    val matches by produceState(emptyList<CodeMatch>(), code, query) {
        value = withContext(Dispatchers.Default) { findInCode(code, query) { ensureActive() } }
    }
    return matches
}

/** The matches between [start] and [end] of a text. */
internal fun marksOf(text: String, start: Int, end: Int, query: String, style: CodeStyle, current: IntRange? = null): List<TextMark> {
    if (query.isEmpty()) return emptyList()
    val marks = ArrayList<TextMark>()
    val from = (start - query.length + 1).coerceAtLeast(0)
    val to = (end + query.length - 1).coerceAtMost(text.length)
    val part = text.substring(from, to)
    var index = part.indexOf(query, ignoreCase = true)
    while (index >= 0) {
        val match = from + index
        marks += TextMark(match, match + query.length, if (match == current?.first) style.currentMatchColor else style.matchColor)
        index = part.indexOf(query, index + query.length, ignoreCase = true)
    }
    return marks
}
