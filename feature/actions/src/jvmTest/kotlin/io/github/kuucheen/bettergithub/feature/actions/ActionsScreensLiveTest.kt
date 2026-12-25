package io.github.kuucheen.bettergithub.feature.actions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.isApiProxyRunning
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.JobPage
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import java.net.URI
import kotlin.test.Test
import kotlinx.serialization.Serializable

@OptIn(ExperimentalTestApi::class)
class ActionsScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val primer = RepoId("primer", "react")
    private val okio = RepoId("square", "okio")

    private fun show(route: Route, name: String, light: Boolean = false, heightDp: Int = 891, act: ScreenTestScope.() -> Unit = {}) =
        liveScreenTest(route, actionsFeature, theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark, heightDp = heightDp) {
            waitForContent()
            act()
            screenshot(name)
        }

    @Test
    fun runs() = show(Route.Actions(cli), "runs-cli")

    @Test
    fun workflow() = show(Route.Actions(primer, idOfWorkflow(primer, "ci.yml")), "runs-workflow", light = true)

    @Test
    fun noWorkflows() = show(Route.Actions(RepoId("octocat", "git-consortium")), "runs-none")

    @Test
    fun failedRun() = withFailedRun(primer, "ci.yml") { run -> show(Route.WorkflowRun(primer, run.id), "run-failed", heightDp = 1500) }

    @Test
    fun runWithArtifacts() = withRun(okio, "build.yml", "success") { run ->
        show(Route.WorkflowRun(okio, run.id), "run-success", light = true, heightDp = 1300)
    }

    @Test
    fun failedJob() = withFailedRun(primer, "ci.yml") { run ->
        val job = jobs(primer, run).first { it.state.isFailure }
        show(Route.Job(primer, run.id, job.id), "job-failed") { waitForLog() }
    }

    @Test
    fun searchInJob() = withRun(cli, "go.yml", "success") { run ->
        val job = jobs(cli, run).first { it.steps.size > 3 }
        show(Route.Job(cli, run.id, job.id), "job-search", light = true) {
            waitForLog()
            compose.onNodeWithContentDescription("Search logs").performClick()
            compose.onNodeWithText("Search logs").performTextInput("version")
            waitForContent()
        }
    }

    @Test
    fun caches() = show(Route.ActionsCaches(okio), "caches")

    @Test
    fun runnersNeedAnAdministrator() = show(Route.ActionsRunners(okio), "runners-forbidden", light = true)

    /** Logs can only be searched once they are there. */
    private fun ScreenTestScope.waitForLog() {
        compose.waitUntil(
            timeoutMillis = 20_000,
        ) { compose.onAllNodesWithContentDescription("Search logs").fetchSemanticsNodes().isNotEmpty() }
        waitForContent()
    }

    @Serializable
    private class Runs(val workflowRuns: List<WorkflowRun>)

    @Serializable
    private class Id(val id: Long)

    private inline fun <reified T> get(path: String): T =
        GitHubClient.json.decodeFromString(URI("http://127.0.0.1:8787/repos/$path").toURL().readText())

    private fun idOfWorkflow(repo: RepoId, file: String): Long? =
        if (isApiProxyRunning()) get<Id>("$repo/actions/workflows/$file").id else null

    private fun jobs(repo: RepoId, run: WorkflowRun): List<Job> = get<JobPage>("$repo/actions/runs/${run.id}/jobs?per_page=100").jobs

    private fun withFailedRun(repo: RepoId, workflow: String, test: (WorkflowRun) -> Unit) = withRun(repo, workflow, "failure", test)

    /** Runs with [conclusion] come and go, so the tests show the latest one. */
    private fun withRun(repo: RepoId, workflow: String, conclusion: String, test: (WorkflowRun) -> Unit) {
        if (!isApiProxyRunning()) return
        get<Runs>("$repo/actions/workflows/$workflow/runs?status=$conclusion&per_page=1").workflowRuns.firstOrNull()?.let(test)
    }
}
