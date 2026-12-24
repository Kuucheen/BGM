package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReportedContentClassifiers
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionCount
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class CommentControllerTest {
    private val requests = mutableListOf<String>()
    private val messages = mutableListOf<String>()
    private var answer = """{"data":{}}"""
    private var comment: CommentUi? = CommentUi(
        id = "IC_1",
        kind = CommentKind.IssueComment,
        author = ActorUi.Ghost,
        association = CommentAuthorAssociation.NONE,
        body = "- [ ] one\n- [x] two",
        bodyHtml = """<input type="checkbox"> <input type="checkbox" checked="">""",
        createdAt = Instant.parse("2026-01-01T12:00:00Z"),
        url = "",
        viewerCanMinimize = true,
    )

    private fun controller(scope: CoroutineScope): CommentController {
        val engine = MockEngine { request ->
            requests += (request.body as TextContent).text
            respond(answer)
        }
        val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY, Dispatchers.Unconfined)
        val github = GitHubClient(HttpClient(engine), cache) { Session(GitHubHost.GitHubCom, "token", "test") }
        return CommentController(CommentActions(github), scope, messages::add) { _, change -> comment = comment?.let(change) }
    }

    @Test
    fun undoesReactionsThatFail() = runTest {
        answer = """{"errors":[{"type":"FORBIDDEN","message":"Locked"}]}"""
        val job = controller(this).react(comment!!, Reaction.Heart)
        assertEquals(listOf(ReactionCount(Reaction.Heart, 1, true)), comment!!.reactions)
        job.join()
        assertEquals(emptyList(), comment!!.reactions)
        assertEquals(listOf("Locked"), messages)
        assertContains(requests.single(), "HEART")
    }

    @Test
    fun checksTasksInTheMarkdown() = runTest {
        answer = """{"errors":[{"type":"FORBIDDEN","message":"No"}]}"""
        val job = controller(this).toggleTask(comment!!, index = 0, checked = true)!!
        assertEquals("- [x] one\n- [x] two", comment!!.body)
        assertEquals(2, Regex("checked=\"\"").findAll(comment!!.bodyHtml).count())
        job.join()
        assertContains(requests.single(), """- [x] one\n- [x] two""")
        assertEquals("- [ ] one\n- [x] two", comment!!.body)
    }

    @Test
    fun hidesWithReasonAndDeletes() = runTest {
        val controller = controller(this)
        controller.hide(comment!!, ReportedContentClassifiers.OFF_TOPIC).join()
        assertEquals("off-topic", comment!!.minimizedReason)
        assertTrue(comment!!.viewerCanUnminimize)
        controller.delete(comment!!).join()
        assertEquals(null, comment)
    }
}
