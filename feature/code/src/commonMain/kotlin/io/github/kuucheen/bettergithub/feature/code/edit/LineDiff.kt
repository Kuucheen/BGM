package io.github.kuucheen.bettergithub.feature.code.edit

/** Texts that differ in more lines than this are shown as completely replaced, which is what they look like anyway. */
private const val MOST_CHANGES = 1_000

/** Lines whose last one has no line break get a mark, so that adding one counts as a change. */
internal const val NO_NEWLINE = '\u0000'

internal class DiffStep(val sign: Char, val line: String)

/** The difference between two texts in the format of `git diff`, without the file names. Null if there is none. */
fun unifiedPatch(old: String, new: String, context: Int = 3): String? {
    if (old == new) return null
    val steps = diffSteps(splitLines(old), splitLines(new))
    val changed = steps.indices.filter { steps[it].sign != ' ' }
    val hunks = mutableListOf<IntRange>()
    for (index in changed) {
        val range = (index - context).coerceAtLeast(0)..(index + context).coerceAtMost(steps.lastIndex)
        val last = hunks.lastOrNull()
        if (last != null && range.first <= last.last + 1) hunks[hunks.lastIndex] = last.first..range.last else hunks += range
    }
    return hunks.joinToString("\n") { formatHunk(steps, it) }
}

private fun formatHunk(steps: List<DiffStep>, range: IntRange): String {
    val hunk = steps.subList(range.first, range.last + 1)
    val before = steps.subList(0, range.first)
    fun position(sign: Char): String {
        val count = hunk.count { it.sign == ' ' || it.sign == sign }
        val start = before.count { it.sign == ' ' || it.sign == sign } + if (count == 0) 0 else 1
        return "$start,$count"
    }
    val lines = hunk.flatMap { step ->
        val line = step.sign + step.line.removeSuffix("$NO_NEWLINE")
        if (step.line.endsWith(NO_NEWLINE)) listOf(line, "\\ No newline at end of file") else listOf(line)
    }
    return (listOf("@@ -${position('-')} +${position('+')} @@") + lines).joinToString("\n")
}

internal fun splitLines(text: String): List<String> = when {
    text.isEmpty() -> emptyList()
    text.endsWith('\n') -> text.dropLast(1).split('\n')
    else -> text.split('\n').let { it.dropLast(1) + (it.last() + NO_NEWLINE) }
}

internal fun diffSteps(old: List<String>, new: List<String>): List<DiffStep> {
    val shortest = minOf(old.size, new.size)
    var start = 0
    while (start < shortest && old[start] == new[start]) start++
    var end = 0
    while (end < shortest - start && old[old.size - 1 - end] == new[new.size - 1 - end]) end++
    val oldMiddle = old.subList(start, old.size - end)
    val newMiddle = new.subList(start, new.size - end)
    val middle = shortestEdit(oldMiddle, newMiddle) ?: (oldMiddle.map { DiffStep('-', it) } + newMiddle.map { DiffStep('+', it) })
    return old.subList(0, start).map { DiffStep(' ', it) } + middle + old.subList(old.size - end, old.size).map { DiffStep(' ', it) }
}

/** The algorithm of Eugene Myers. Returns null when there are too many changes. */
private fun shortestEdit(old: List<String>, new: List<String>): List<DiffStep>? {
    val limit = minOf(old.size + new.size, MOST_CHANGES)
    val furthest = IntArray(2 * limit + 2)
    val history = mutableListOf<IntArray>()
    for (changes in 0..limit) {
        history += furthest.copyOf()
        for (diagonal in -changes..changes step 2) {
            val goDown = diagonal == -changes || (diagonal != changes && furthest[limit + diagonal - 1] < furthest[limit + diagonal + 1])
            var x = if (goDown) furthest[limit + diagonal + 1] else furthest[limit + diagonal - 1] + 1
            var y = x - diagonal
            while (x < old.size && y < new.size && old[x] == new[y]) {
                x++
                y++
            }
            furthest[limit + diagonal] = x
            if (x >= old.size && y >= new.size) return walkBack(old, new, history, limit)
        }
    }
    return null
}

private fun walkBack(old: List<String>, new: List<String>, history: List<IntArray>, middle: Int): List<DiffStep> {
    val steps = ArrayDeque<DiffStep>()
    var x = old.size
    var y = new.size
    for (changes in history.lastIndex downTo 1) {
        val furthest = history[changes]
        val diagonal = x - y
        val goDown = diagonal == -changes || (diagonal != changes && furthest[middle + diagonal - 1] < furthest[middle + diagonal + 1])
        val previousX = if (goDown) furthest[middle + diagonal + 1] else furthest[middle + diagonal - 1]
        val previousY = previousX - if (goDown) diagonal + 1 else diagonal - 1
        while (x > previousX && y > previousY) {
            steps.addFirst(DiffStep(' ', old[--x]))
            y--
        }
        if (goDown) steps.addFirst(DiffStep('+', new[--y])) else steps.addFirst(DiffStep('-', old[--x]))
    }
    while (x > 0) steps.addFirst(DiffStep(' ', old[--x]))
    return steps
}
