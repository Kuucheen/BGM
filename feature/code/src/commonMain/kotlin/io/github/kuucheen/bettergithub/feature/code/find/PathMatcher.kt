package io.github.kuucheen.bettergithub.feature.code.find

import kotlin.math.max

/** A path that fits what somebody typed. [positions] are the characters to highlight. */
class PathMatch(val path: String, val positions: List<Int>)

private const val WHOLE_IN_NAME = 10_000
private const val WHOLE_IN_PATH = 5_000
private const val IMPOSSIBLE = Int.MIN_VALUE / 2

/** The best [limit] matches for [query], best first. Its letters may be spread over a path, ignoring case and spaces. */
fun findPaths(paths: List<String>, query: String, limit: Int): List<PathMatch> {
    val letters = query.filterNot { it.isWhitespace() }
    if (letters.isEmpty()) return paths.take(limit).map { PathMatch(it, emptyList()) }
    return paths.mapNotNull { path -> scorePath(path, letters)?.let { path to it } }
        .sortedByDescending { it.second }
        .take(limit)
        .map { (path, _) -> PathMatch(path, positionsIn(path, letters)) }
}

/** How well [path] fits, or null when letters are missing. Matches in one piece count most, above all in the file name. */
internal fun scorePath(path: String, letters: String): Int? {
    if (!containsInOrder(path, letters)) return null
    val nameStart = path.lastIndexOf('/') + 1
    val whole = wholeMatch(path, letters)
    if (whole < 0) return alignment(path, letters).last().max() - path.length / 4
    val base = if (whole >= nameStart) WHOLE_IN_NAME else WHOLE_IN_PATH
    val exact = if (whole == nameStart && path.length - nameStart == letters.length) 500 else 0
    val wordStart = if (isWordStart(path, whole)) 200 else 0
    return base + exact + wordStart - path.length
}

/** The characters of [path] that stand for [letters], which it has to contain. */
internal fun positionsIn(path: String, letters: String): List<Int> {
    val whole = wholeMatch(path, letters)
    if (whole >= 0) return List(letters.length) { whole + it }
    val scores = alignment(path, letters)
    val positions = ArrayDeque<Int>()
    var position = scores.last().indexOfMax(path.length)
    for (letter in letters.lastIndex downTo 0) {
        positions.addFirst(position)
        if (letter == 0) break
        val row = scores[letter - 1]
        val before = row.indexOfMax(position)
        val isRun = position > 0 && row[position - 1] + RUN_BONUS >= row[before]
        position = if (isRun) position - 1 else before
    }
    return positions
}

private fun wholeMatch(path: String, letters: String): Int {
    val inName = path.indexOf(letters, path.lastIndexOf('/') + 1, ignoreCase = true)
    return if (inName >= 0) inName else path.lastIndexOf(letters, ignoreCase = true)
}

private fun containsInOrder(path: String, letters: String): Boolean {
    var position = -1
    return letters.all { letter ->
        position = path.indexOf(letter, position + 1, ignoreCase = true)
        position >= 0
    }
}

private const val RUN_BONUS = 12
private const val WORD_BONUS = 10
private const val NAME_BONUS = 4

/** For every letter, the best score of a match that puts it at a certain position. */
private fun alignment(path: String, letters: String): Array<IntArray> {
    val nameStart = path.lastIndexOf('/') + 1
    val scores = Array(letters.length) { IntArray(path.length) { IMPOSSIBLE } }
    letters.forEachIndexed { letter, char ->
        var bestBefore = if (letter == 0) 0 else IMPOSSIBLE
        for (position in path.indices) {
            val previous = if (letter > 0 && position > 0) scores[letter - 1][position - 1] else IMPOSSIBLE
            bestBefore = maxOf(bestBefore, previous)
            if (!path[position].equals(char, ignoreCase = true) || bestBefore == IMPOSSIBLE) continue
            val bonus = (if (isWordStart(path, position)) WORD_BONUS else 0) + if (position >= nameStart) NAME_BONUS else 0
            scores[letter][position] = maxOf(bestBefore, previous + RUN_BONUS) + bonus
        }
    }
    return scores
}

/** The position of the highest value before [end], the last one if there are several. */
private fun IntArray.indexOfMax(end: Int): Int {
    var best = 0
    for (index in 0 until end) if (this[index] >= this[best]) best = index
    return best
}

private fun isWordStart(path: String, position: Int): Boolean {
    if (position == 0) return true
    val before = path[position - 1]
    return before in "/._- " || (before.isLowerCase() && path[position].isUpperCase())
}
