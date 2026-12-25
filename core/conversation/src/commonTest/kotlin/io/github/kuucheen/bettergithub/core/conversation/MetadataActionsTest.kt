package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.content.TextContent
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class MetadataActionsTest {
    private val requests = mutableListOf<String>()
    private val pull = SubjectRef("PR_1", RepoId("cli", "cli"), 12, SubjectKind.PullRequest)

    private fun reviewer(id: String, login: String, kind: ActorKind) = ActorUi(id, login, null, null, "", kind)

    private val octocat = reviewer("U_1", "octocat", ActorKind.User)
    private val copilot = reviewer("BOT_1", "copilot-pull-request-reviewer", ActorKind.Bot)
    private val team = reviewer("T_1", "cli/reviewers", ActorKind.Team)

    private fun actions(): MetadataActions {
        val engine = MockEngine { request ->
            requests += "${request.method.value} ${request.url.encodedPath} ${(request.body as TextContent).text}"
            respond("""{"data":{}}""")
        }
        val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY, Dispatchers.Unconfined)
        return MetadataActions(GitHubClient(HttpClient(engine), cache) { Session(GitHubHost.GitHubCom, "token", "test") })
    }

    @Test
    fun requestsOnlyNewReviews() = runTest {
        actions().changeReviewRequests(pull, from = listOf(octocat), to = listOf(octocat, copilot, team))
        val request = requests.single()
        assertContains(request, "union: true")
        assertContains(request, """"userIds":[],"botIds":["BOT_1"],"teamIds":["T_1"]""")
    }

    @Test
    fun withdrawsOnlyRemovedRequests() = runTest {
        actions().changeReviewRequests(pull, from = listOf(octocat, copilot, team), to = listOf(octocat))
        assertEquals(
            "DELETE /repos/cli/cli/pulls/12/requested_reviewers " +
                """{"reviewers":["copilot-pull-request-reviewer[bot]"],"team_reviewers":["reviewers"]}""",
            requests.single(),
        )
    }
}
