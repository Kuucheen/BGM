package io.github.kuucheen.bettergithub.feature.actions.log

import io.github.kuucheen.bettergithub.feature.actions.workflow.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A place where the searched text occurs. [start] counts characters of the line without escape codes. */
data class LogMatch(val step: Int, val line: Int, val start: Int)

const val MAX_MATCHES = 5_000

/** Searches the logs of all steps, ignoring case. Stops after [MAX_MATCHES], more are of no use to anybody. */
suspend fun findInLogs(sections: Map<Int, LogSection>, query: String): List<LogMatch> = withContext(Dispatchers.Default) {
    val matches = mutableListOf<LogMatch>()
    if (query.isEmpty()) return@withContext matches
    for ((step, section) in sections.entries.sortedBy { it.key }) {
        for (line in 0 until section.lineCount) {
            if (line % 1_000 == 0) ensureActive()
            if (section.kind(line) == LineKind.EndGroup) continue
            occurrences(parseAnsi(section.line(line).text).text, query).forEach { start ->
                matches += LogMatch(step, line, start)
                if (matches.size == MAX_MATCHES) return@withContext matches
            }
        }
    }
    matches
}

/** Where [query] starts in [text], ignoring case. */
fun occurrences(text: String, query: String): List<Int> {
    if (query.isEmpty()) return emptyList()
    val found = mutableListOf<Int>()
    var index = text.indexOf(query, ignoreCase = true)
    while (index >= 0) {
        found += index
        index = text.indexOf(query, index + query.length, ignoreCase = true)
    }
    return found
}
