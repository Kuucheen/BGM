package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.commands
import io.github.kuucheen.bettergithub.feature.actions.details.buildJobGraph
import io.github.kuucheen.bettergithub.feature.actions.details.groupJobs
import io.github.kuucheen.bettergithub.feature.actions.runs.mergeRuns
import io.github.kuucheen.bettergithub.feature.actions.workflow.JobDefinition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class JobsTest {
    private fun job(name: String, conclusion: String? = "success") =
        Job(
            name.hashCode().toLong(),
            1,
            "node",
            name,
            status = if (conclusion == null) "in_progress" else "completed",
            conclusion = conclusion,
        )

    private val now = Instant.parse("2026-12-24T12:00:00Z")

    private fun run(id: Long, status: String = "completed", conclusion: String? = "failure", age: Int = 1) = WorkflowRun(
        id, "node", runNumber = id.toInt(), event = "push", status = status, conclusion = conclusion, workflowId = 1, headSha = "abc",
        createdAt = now - age.days, updatedAt = now - age.days,
    )

    private val definitions = listOf(
        JobDefinition("build", "Build ${'$'}{{ matrix.os }}", emptyList()),
        JobDefinition("lint", null, emptyList()),
        JobDefinition("test", null, listOf("build")),
        JobDefinition("deploy", null, listOf("build", "test", "lint")),
    )

    @Test
    fun graphFollowsTheNeedsOfTheWorkflowFile() {
        val jobs = listOf(job("Build ubuntu"), job("Build windows", null), job("lint"), job("test (1)"), job("deploy / prod"))
        val graph = buildJobGraph(definitions, jobs, isActive = false)!!
        assertEquals(listOf("build" to 0, "lint" to 0, "test" to 1, "deploy" to 2), graph.map { it.key to it.stage })
        assertEquals(listOf("test", "lint"), graph.last().needs)
        assertEquals(2, graph.first().jobs.size)
        assertEquals(RunState.InProgress, graph.first().state)
    }

    @Test
    fun graphShowsJobsToComeOnlyWhileRunning() {
        val jobs = listOf(job("Build ubuntu"), job("test"))
        assertEquals(4, buildJobGraph(definitions, jobs, isActive = true)!!.size)
        assertEquals(2, buildJobGraph(definitions, jobs, isActive = false)!!.size)
    }

    @Test
    fun noGraphWithoutConnectionsOrWithUnknownJobs() {
        assertNull(buildJobGraph(definitions, listOf(job("lint")), isActive = false))
        assertNull(buildJobGraph(definitions, listOf(job("something else")), isActive = false))
    }

    @Test
    fun jobsThatWaitForEachOtherDontHang() {
        val circle = listOf(JobDefinition("a", null, listOf("b")), JobDefinition("b", null, listOf("a")))
        assertEquals(2, buildJobGraph(circle, listOf(job("a"), job("b")), isActive = false)!!.size)
    }

    @Test
    fun groupsMatrixAndReusableWorkflows() {
        val groups = groupJobs(
            listOf(job("lint"), job("test (ubuntu, 22)"), job("test (windows, 22)", "failure"), job("ci / a"), job("ci / b")),
        )
        assertEquals(listOf("lint", "test", "ci"), groups.map { it.title })
        assertEquals(listOf("ubuntu, 22", "windows, 22"), groups[1].entries.map { it.label })
        assertEquals(RunState.Failure, groups[1].state)
        assertEquals("solo (1)", groupJobs(listOf(job("solo (1)"))).single().title)
    }

    @Test
    fun offersCommandsThatFitTheState() {
        assertEquals(
            listOf(RunCommand.RerunAll, RunCommand.RerunFailed, RunCommand.DeleteLogs, RunCommand.Delete),
            run(1).commands(now),
        )
        assertEquals(listOf(RunCommand.DeleteLogs, RunCommand.Delete), run(1, age = 40).commands(now))
        assertEquals(listOf(RunCommand.Cancel, RunCommand.ForceCancel), run(1, "in_progress", null).commands(now))
        assertEquals(RunCommand.Approve, run(1, conclusion = "action_required").commands(now).first())
    }

    @Test
    fun newRunsAppearOnTopOfKnownOnes() {
        val merged = mergeRuns(listOf(run(2, "in_progress", null), run(1)), listOf(run(3), run(2)))
        assertEquals(listOf(3L, 2L, 1L), merged.map { it.id })
        assertEquals(RunState.Failure, merged[1].state)
    }
}
