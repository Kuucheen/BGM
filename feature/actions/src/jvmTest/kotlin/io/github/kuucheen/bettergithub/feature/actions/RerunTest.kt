package io.github.kuucheen.bettergithub.feature.actions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import org.koin.dsl.module

/** Starting a job again from its own page has to show on the page of the run, which waits further back or opens anew. */
@OptIn(ExperimentalTestApi::class)
class RerunTest {
    private val repo = RepoId("octo", "app")
    private val run = Route.WorkflowRun(repo, 5)
    private val job = Route.Job(repo, 5, 1)

    /** What GitHub reports, which stays the old attempt for a while after the job was started again. */
    @Volatile private var attempt = 1
    @Volatile private var reruns = 0

    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    if (request.method == HttpMethod.Post && request.url.encodedPath.endsWith("/rerun")) reruns++
                    val body = answer(request.url.encodedPath.removePrefix("/repos/octo/app/"))
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single<SessionProvider> { SessionProvider { Session(GitHubHost.GitHubCom, "token", "test") } }
    }

    @Test
    fun theRunFurtherBackFollowsTheNewAttempt() = screenTest(run, actionsFeature, extraModule = fixtures) {
        waitForContent(settleMillis = 400)
        compose.onNodeWithText("Failure", substring = true).assertExists()
        navigator.navigate(job)
        rerunJob()
        showsTheNewAttempt()
    }

    @Test
    fun aRunThatOpensAfterwardsFollowsTheNewAttempt() = screenTest(job, actionsFeature, extraModule = fixtures) {
        rerunJob()
        showsTheNewAttempt()
    }

    private fun ScreenTestScope.rerunJob() {
        waitForContent(settleMillis = 400)
        compose.onNodeWithContentDescription("More options").performClick()
        waitForContent(settleMillis = 200)
        compose.onNodeWithText("Re-run job").performClick()
        waitForContent(settleMillis = 200)
        compose.onNode(hasText("Re-run jobs") and hasAnyAncestor(isDialog())).performClick()
        waitForContent(settleMillis = 400)
        assertEquals(1, reruns)
        assertEquals(run, navigator.stack.last())
    }

    private fun ScreenTestScope.showsTheNewAttempt() {
        compose.onNodeWithText("Latest attempt #2").assertExists()
        compose.onNodeWithText("Queued", substring = true).assertExists()
        attempt = 2
        waitForContent(settleMillis = 3_000)
        compose.onNodeWithText("Latest attempt #2").assertExists()
        compose.onNodeWithText("Success", substring = true).assertExists()
    }

    private fun answer(path: String): String? {
        val conclusion = if (attempt == 1) "failure" else "success"
        val time = Clock.System.now() - 1.hours
        val job = """
            {"id":$attempt,"run_id":5,"node_id":"J_$attempt","name":"build","status":"completed","conclusion":"$conclusion",
            "started_at":"$time","completed_at":"$time"}
        """
        return when (path) {
            "/graphql" -> HEADER
            "actions/runs/5" -> """
                {"id":5,"node_id":"R_5","name":"Release","display_title":"Prepare version 2.0","run_number":12,"run_attempt":$attempt,
                "event":"push","status":"completed","conclusion":"$conclusion","workflow_id":7,"head_branch":"main",
                "head_sha":"1a2b3c4d5e6f",
                "created_at":"$time","updated_at":"$time","run_started_at":"$time"}
            """
            "actions/runs/5/jobs" -> """{"total_count":1,"jobs":[$job]}"""
            "actions/jobs/1" -> job
            "actions/jobs/1/rerun" -> "{}"
            else -> null
        }
    }

    private companion object {
        const val HEADER = """
            {"data":{"repository":{"__typename":"Repository","id":"R_1","name":"app","owner":{"__typename":"Organization","id":"O_1",
            "login":"octo","avatarUrl":""},"visibility":"PUBLIC","isArchived":false,"isDisabled":false,"isTemplate":false,"isMirror":false,
            "hasIssuesEnabled":true,"hasDiscussionsEnabled":false,"hasProjectsEnabled":false,"hasWikiEnabled":false,
            "viewerPermission":"ADMIN","viewerCanAdminister":true,"defaultBranchRef":{"id":"B_1","name":"main"},
            "issues":{"totalCount":3},"pullRequests":{"totalCount":1}}}}
        """
    }
}
