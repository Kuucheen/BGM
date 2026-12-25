package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.runs.mergeRuns
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class RunListTest {
    private val time = Instant.parse("2026-01-01T10:00:00Z")

    private fun run(id: Long, attempt: Int, status: String) = WorkflowRun(
        id, "R_$id", runNumber = id.toInt(), runAttempt = attempt, event = "push", status = status, workflowId = 1, headSha = "abc",
        createdAt = time, updatedAt = time,
    )

    @Test
    fun aRunThatWasStartedAgainDoesNotJumpBack() {
        val shown = listOf(run(2, 2, "queued"), run(1, 1, "in_progress"))
        val latest = listOf(run(3, 1, "queued"), run(2, 1, "completed"), run(1, 1, "completed"))
        assertEquals(
            listOf(3L to "queued", 2L to "queued", 1L to "completed"),
            mergeRuns(shown, latest).map { it.id to it.status },
        )
    }
}
