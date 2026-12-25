package io.github.kuucheen.bettergithub.feature.actions.log

import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.Step
import io.github.kuucheen.bettergithub.feature.actions.workflow.text

/** The part of [text] that belongs to one step. Its lines are counted from 0. */
class LogSection(private val text: LogText, private val first: Int, val lineCount: Int) {
    constructor(text: LogText) : this(text, 0, text.lineCount)

    fun kind(line: Int): LineKind = text.kind(first + line)

    fun line(line: Int): LogLine = text.line(first + line)

    /** The number github.com shows next to [line], or null for lines that continue the one above. */
    fun number(line: Int): Int? =
        if (line == 0 || text.startsEntry(first + line)) text.entry(first + line) - text.entry(first) + 1 else null

    val lastNumber: Int get() = if (lineCount == 0) 0 else text.entry(first + lineCount - 1) - text.entry(first) + 1

    /** Length of the longest line in bytes. */
    val maxLength: Int by lazy { (first until first + lineCount).maxOfOrNull(text::length) ?: 0 }

    fun bytes(): ByteArray = text.bytes(first until first + lineCount)
}

/**
 * Finds out which lines of a job's log were written by which step. The result is keyed by the number of the step.
 *
 * GitHub only says in which second a step started, and short steps share that second. Within it, the first line
 * that looks like the beginning of a step counts: the runner prints one for each.
 */
fun splitIntoSteps(log: LogText, steps: List<Step>): Map<Int, LogSection> {
    val withOutput = steps.sortedBy { it.number }.filter { it.startedAt != null && it.state != RunState.Skipped }
    val starts = mutableListOf<Int>()
    var cursor = 0
    withOutput.forEachIndexed { index, step ->
        val start = if (index == 0) 0 else findStart(log, step, cursor)
        starts += start
        cursor = minOf(start + 1, log.lineCount)
    }
    return withOutput.indices.associate { index ->
        val end = starts.getOrElse(index + 1) { log.lineCount }
        withOutput[index].number to LogSection(log, starts[index], end - starts[index])
    }
}

private fun findStart(log: LogText, step: Step, from: Int): Int {
    val second = step.startedAt!!.epochSeconds
    var line = from
    while (line < log.lineCount && (log.epochSecond(line) ?: Long.MIN_VALUE) < second) line++
    val earliest = line
    while (line < log.lineCount && (log.epochSecond(line) ?: second) <= second) {
        if (log.opensStep(line, step.name)) return line
        line++
    }
    return earliest
}

private val OPENING_GROUPS = listOf("Run ", "Pull down action image", "Build container for action use", "Checking docker version")
private val LAST_STEP_OPENINGS = listOf("Evaluate and set job outputs", "Uploading runner diagnostic logs", "Cleaning up orphan processes")

private fun LogText.opensStep(line: Int, stepName: String): Boolean = when {
    stepName == "Complete job" -> line(line).text in LAST_STEP_OPENINGS
    stepName.startsWith("Post ") -> line(line).text.startsWith("Post job cleanup")
    stepName == "Stop containers" -> line(line).text.startsWith(
        "Print service container logs",
    ) || line(line).text.startsWith("Stop and remove container")
    else -> kind(line) == LineKind.Group && OPENING_GROUPS.any(line(line).text::startsWith)
}
