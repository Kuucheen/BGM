package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class ActionsApiTest {
    private val requests = mutableListOf<String>()

    private fun api(response: String = "", status: HttpStatusCode = HttpStatusCode.OK): ActionsApi {
        val engine = MockEngine { request ->
            val path = request.url.encodedPath.removePrefix("/repos/octo/app/actions")
            requests += listOfNotNull(request.method.value, path, (request.body as? TextContent)?.text).joinToString(" ")
            respond(response, status)
        }
        val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "bettergithub-tests", Dispatchers.Unconfined)
        return ActionsApi(GitHubClient(HttpClient(engine), cache) { Session(GitHubHost.GitHubCom, "token", "test") }, RepoId("octo", "app"))
    }

    @Test
    fun startsAWorkflow() = runTest {
        assertEquals(42, api("""{"workflow_run_id":42}""").dispatch(7, "main", mapOf("level" to "debug")))
        assertEquals("""POST /workflows/7/dispatches {"ref":"main","inputs":{"level":"debug"},"return_run_details":true}""", requests.single())
    }

    @Test
    fun olderServersDontTellWhichRunWasStarted() = runTest {
        assertNull(api(status = HttpStatusCode.NoContent).dispatch(7, "main", emptyMap()))
    }

    @Test
    fun refusedInputsAreReported() = runTest {
        val message = "Unexpected inputs provided"
        val api = api("""{"message":"$message"}""", HttpStatusCode.UnprocessableEntity)
        assertEquals(message, assertFailsWith<GitHubException> { api.dispatch(7, "main", emptyMap()) }.message)
    }

    @Test
    fun sendsCommands() = runTest {
        val api = api()
        api.send(RunCommand.RerunFailed, 5, debug = true)
        api.send(RunCommand.ForceCancel, 5)
        api.send(RunCommand.DeleteLogs, 5)
        api.reviewDeployments(5, listOf(1, 2), approve = false, comment = "Not today")
        assertEquals(
            listOf(
                """POST /runs/5/rerun-failed-jobs {"enable_debug_logging":true}""",
                "POST /runs/5/force-cancel",
                "DELETE /runs/5/logs",
                """POST /runs/5/pending_deployments {"environment_ids":[1,2],"state":"rejected","comment":"Not today"}""",
            ),
            requests,
        )
    }
}
