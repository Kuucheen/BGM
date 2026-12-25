package io.github.kuucheen.bettergithub.feature.code.push

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.SYSTEM
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PusherTest {
    private val repo = RepoId("cli", "cli")
    private val requests = mutableListOf<Pair<String, String>>()
    private val answers = mutableMapOf(
        "BranchFile" to """{"data":{"repository":{"__typename":"Repository","head":{"__typename":"Commit","oid":"h2"},"file":{"__typename":"Blob","oid":"b1"}}}}""",
        "CommitChanges" to """{"data":{"createCommitOnBranch":{"commit":{"oid":"c1"}}}}""",
        "CreateBranch" to """{"data":{"createRef":{"ref":{"id":"R1","name":"octocat-patch-1"}}}}""",
        "DeleteBranch" to """{"data":{"deleteRef":{"clientMutationId":null}}}""",
        "CommitOid" to """{"data":{"repository":{"id":"F1","object":null}}}""",
        "POST /repos/cli/cli/forks" to """{"full_name":"octocat/cli-1"}""",
        "GET /repos/octocat/cli-1/commits/HEAD" to "{}",
    )

    private val engine = MockEngine { request ->
        val body = (request.body as? TextContent)?.text.orEmpty()
        val isGraphQl = request.url.encodedPath.endsWith("graphql")
        val name = if (isGraphQl) Json.parseToJsonElement(body).jsonObject.getValue("operationName").jsonPrimitive.content else "${request.method.value} ${request.url.encodedPath}"
        requests += name to body
        respond(answers.getValue(name), headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }
    private val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "bettergithub-tests", Dispatchers.Unconfined)
    private val pusher = Pusher(GitHubClient(HttpClient(engine), cache) { Session(GitHubHost.GitHubCom, "token", "test") })

    private val message = CommitMessage("Update a", "")
    private val edit = FileEdit("a.txt", "hi".encodeToByteArray(), previousPath = "a.txt", basedOn = "b1")

    private fun target(canWrite: Boolean = true) = PushTarget("R0", "octocat", "trunk", "h1", canWrite, obstacle = null, isLocked = false)

    @Test
    fun commitsOnTopOfTheNewestCommit() = runTest {
        assertEquals(PushResult.Direct("trunk"), pusher.push(repo, target(), listOf(edit), message, newBranch = null))
        assertEquals(listOf("BranchFile", "CommitChanges"), requests.map { it.first })
        val body = requests.last().second
        listOf("\"expectedHeadOid\":\"h2\"", "\"contents\":\"aGk=\"", "\"branchName\":\"trunk\"", "\"deletions\":[]").forEach { assertTrue(it in body, body) }
    }

    @Test
    fun refusesToOverwriteOtherChanges() = runTest {
        val outdated = FileEdit("a.txt", "hi".encodeToByteArray(), previousPath = "a.txt", basedOn = "old")
        assertFailsWith<GitHubException.Conflict> { pusher.push(repo, target(), listOf(outdated), message, newBranch = null) }
        assertEquals(listOf("BranchFile"), requests.map { it.first })
    }

    @Test
    fun refusesToRenameOntoAnotherFile() = runTest {
        val moved = FileEdit("b.txt", "hi".encodeToByteArray(), previousPath = "a.txt", basedOn = "b1")
        assertFailsWith<GitHubException.Conflict> { pusher.push(repo, target(), listOf(moved), message, newBranch = null) }
        assertTrue("\"h2:b.txt\"" in requests.last().second)
    }

    @Test
    fun leavesTheForkAloneWhenTheNameIsTaken() = runTest {
        answers["CreateBranch"] = """{"data":null,"errors":[{"message":"A ref named \"refs/heads/x\" already exists in the repository."}]}"""
        assertFailsWith<GitHubException> { pusher.push(repo, target(canWrite = false), listOf(edit), message, newBranch = "x") }
        assertEquals("CreateBranch", requests.last().first)
    }

    @Test
    fun removesTheNewBranchWhenTheCommitFails() = runTest {
        answers["CommitChanges"] = """{"data":null,"errors":[{"message":"No"}]}"""
        assertFailsWith<GitHubException> { pusher.push(repo, target(), listOf(edit), message, newBranch = "x", base = "h0") }
        assertTrue("\"oid\":\"h0\"" in requests.first().second)
        assertEquals(listOf("CreateBranch", "CommitChanges", "DeleteBranch"), requests.map { it.first })
    }

    @Test
    fun proposesFromAForkWithoutWriteAccess() = runTest {
        val result = pusher.push(repo, target(canWrite = false), listOf(edit), message, newBranch = "octocat-patch-1")
        assertEquals(PushResult.NewBranch("trunk", "octocat:octocat-patch-1"), result)
        assertTrue("\"repositoryNameWithOwner\":\"octocat/cli-1\"" in requests.last().second)
    }

    @Test
    fun movingAFileDeletesTheOldOne() {
        val moved = FileEdit("b/a.txt", ByteArray(0), previousPath = "a.txt", basedOn = "b1")
        assertEquals(listOf("a.txt"), listOf(moved).toFileChanges().deletions.getOrNull()?.map { it.path })
        assertEquals("Rename a.txt to a.txt", suggestMessage(listOf(moved)))
        assertEquals("Delete a.txt", suggestMessage(listOf(FileEdit("a.txt", null, basedOn = "b1"))))
        assertEquals("octocat-patch-2", nextPatchBranch("octocat", listOf("octocat-patch-1", "octocat-patch-3")))
    }
}
