package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.api.Step
import io.github.kuucheen.bettergithub.feature.actions.log.LogText
import io.github.kuucheen.bettergithub.feature.actions.log.splitIntoSteps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class StepSplitterTest {
    private fun step(number: Int, name: String, second: Int?, conclusion: String = "success") =
        Step(number, name, "completed", conclusion, second?.let { Instant.parse("2026-12-23T22:12:${it.toString().padStart(2, '0')}Z") })

    private fun split(steps: List<Step>, vararg lines: Pair<Int, String>): Map<Int, List<String>> {
        val text = lines.joinToString("\n") { (second, text) -> "2026-12-23T22:12:${second.toString().padStart(2, '0')}.1234567Z $text" }
        return splitIntoSteps(LogText.parse(text.encodeToByteArray()), steps)
            .mapValues { (_, section) -> (0 until section.lineCount).map { section.line(it).text } }
    }

    @Test
    fun usesTheSecondInWhichAStepStarted() = assertEquals(
        mapOf(1 to listOf("runner", "ready"), 2 to listOf("Run test", "ok")),
        split(listOf(step(1, "Set up job", 1), step(2, "Test", 5)), 1 to "runner", 2 to "ready", 5 to "##[group]Run test", 9 to "ok"),
    )

    @Test
    fun stepsInTheSameSecondStartWhereTheyIntroduceThemselves() = assertEquals(
        mapOf(1 to listOf("runner"), 2 to listOf("Run a", "a"), 3 to listOf("Run b", "Details", "b"), 5 to listOf("Post job cleanup.")),
        split(
            listOf(step(1, "Set up job", 1), step(2, "A", 1), step(3, "B", 1), step(4, "C", 1, "skipped"), step(5, "Post A", 1)),
            1 to "runner", 1 to "##[group]Run a", 1 to "a", 1 to "##[group]Run b", 1 to "##[group]Details", 1 to "b",
            1 to "Post job cleanup.",
        ),
    )

    @Test
    fun stepsWithoutOutputAreEmpty() = assertEquals(
        mapOf(1 to listOf("runner"), 2 to emptyList()),
        split(listOf(step(1, "Set up job", 1), step(2, "Silent", 3), step(3, "Never started", null)), 1 to "runner"),
    )
}
