package io.github.kuucheen.bettergithub.feature.actions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import kotlin.test.Test
import org.koin.dsl.module

/** What only people with write access can see. These tests show made-up answers, since nobody may change real repositories. */
@OptIn(ExperimentalTestApi::class)
class ActionsForMaintainersTest {
    private val repo = RepoId("octo", "app")

    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val body = answers[request.url.encodedPath.removePrefix("/repos/octo/app/")]
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single<SessionProvider> { SessionProvider { Session(GitHubHost.GitHubCom, "token", "test") } }
    }

    private fun show(route: Route, name: String, light: Boolean = false, act: ScreenTestScope.() -> Unit = {}) =
        screenTest(route, actionsFeature, theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark, extraModule = fixtures) {
            waitForContent()
            act()
            screenshot(name)
        }

    @Test
    fun startsAWorkflow() = show(Route.Actions(repo, 7), "dispatch") {
        compose.onNodeWithText("Run workflow").performClick()
        waitForContent()
        compose.onNodeWithText("Which version to release", substring = true).assertExists()
        compose.onNodeWithText("debug").assertExists()
    }

    @Test
    fun reviewsDeployments() = show(Route.WorkflowRun(repo, 5), "deployment-review", light = true) {
        compose.onNodeWithText("Needs approval from hubot or Release team").assertExists()
        compose.onNodeWithText("Review").performClick()
        waitForContent()
        compose.onNodeWithText("Approve and deploy").assertExists()
    }

    @Test
    fun listsRunners() = show(Route.ActionsRunners(repo), "runners") {
        compose.onNodeWithText("Idle · Linux · version 2.330.0").assertExists()
        compose.onNodeWithText("Selected repositories").assertExists()
    }

    private val answers = mapOf(
        "/graphql" to """
            {"data":{"repository":{"__typename":"Repository","id":"R_1","name":"app","owner":{"__typename":"Organization","id":"O_1",
            "login":"octo","avatarUrl":""},"visibility":"PUBLIC","isArchived":false,"isDisabled":false,"isTemplate":false,"isMirror":false,
            "hasIssuesEnabled":true,"hasDiscussionsEnabled":false,"hasProjectsEnabled":false,"hasWikiEnabled":false,
            "viewerPermission":"ADMIN","viewerCanAdminister":true,"defaultBranchRef":{"id":"B_1","name":"main"},
            "issues":{"totalCount":3},"pullRequests":{"totalCount":1}}}}
        """,
        "actions/workflows" to """
            {"total_count":1,"workflows":[{"id":7,"node_id":"W_7","name":"Release","path":".github/workflows/release.yml","state":"active"}]}
        """,
        "actions/workflows/7/runs" to """{"total_count":1,"workflow_runs":[$RUN]}""",
        "contents/.github/workflows/release.yml" to """
            on:
              workflow_dispatch:
                inputs:
                  version:
                    description: Which version to release
                    required: true
                  level:
                    description: Log level
                    type: choice
                    options: [info, debug]
                    default: debug
                  dry_run:
                    description: Only check whether it would work
                    type: boolean
            jobs:
              build:
                runs-on: ubuntu-latest
              deploy:
                needs: build
        """.trimIndent(),
        "actions/runs/5" to RUN,
        "actions/runs/5/jobs" to """
            {"total_count":2,"jobs":[
            {"id":1,"run_id":5,"node_id":"J_1","name":"build","status":"completed","conclusion":"success",
            "started_at":"2026-12-24T10:00:00Z","completed_at":"2026-12-24T10:03:10Z"},
            {"id":2,"run_id":5,"node_id":"J_2","name":"deploy","status":"waiting"}]}
        """,
        "actions/runs/5/pending_deployments" to """
            [{"environment":{"id":9,"name":"production"},"current_user_can_approve":true,"reviewers":[
            {"type":"User","reviewer":{"login":"hubot"}},{"type":"Team","reviewer":{"name":"Release team"}}]},
            {"environment":{"id":10,"name":"staging"},"wait_timer":30,"current_user_can_approve":true}]
        """,
        "actions/runners" to """
            {"total_count":3,"runners":[
            {"id":1,"name":"build-01","os":"Linux","status":"online","busy":false,"version":"2.330.0",
            "labels":[{"name":"self-hosted"},{"name":"Linux"},{"name":"X64"},{"name":"gpu"}]},
            {"id":2,"name":"build-02-with-a-very-long-name-in-the-data-center","os":"Windows","status":"online","busy":true,"ephemeral":true,
            "labels":[{"name":"self-hosted"},{"name":"Windows"}]},
            {"id":3,"name":"mac-mini","os":"macOS","status":"offline","busy":false,"labels":[{"name":"self-hosted"},{"name":"macOS"}]}]}
        """,
        "/orgs/octo/actions/runner-groups" to """
            {"total_count":2,"runner_groups":[{"id":1,"name":"Default","visibility":"all","default":true},
            {"id":2,"name":"Deployments","visibility":"selected","restricted_to_workflows":false}]}
        """,
    )

    private companion object {
        const val RUN = """
            {"id":5,"node_id":"R_5","name":"Release","display_title":"Prepare version 2.0","run_number":12,"event":"push",
            "status":"waiting","conclusion":null,"workflow_id":7,"path":".github/workflows/release.yml","head_branch":"main",
            "head_sha":"1a2b3c4d5e6f","actor":{"login":"octocat"},
            "created_at":"2026-12-24T10:00:00Z","updated_at":"2026-12-24T10:03:10Z","run_started_at":"2026-12-24T10:00:00Z"}
        """
    }
}
