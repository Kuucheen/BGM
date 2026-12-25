package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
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
import kotlin.test.assertFailsWith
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

    /** What GitHub answers when asked for the comment. */
    private var current = "- [ ] one\\n- [x] two"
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
            val text = (request.body as TextContent).text
            if ("query CurrentComment" in text) {
                respond(storedComment())
            } else {
                requests += text
                respond(answer)
            }
        }
        val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY, Dispatchers.Unconfined)
        val github = GitHubClient(HttpClient(engine), cache) { Session(GitHubHost.GitHubCom, "token", "test") }
        return CommentController(CommentActions(github), scope, messages::add) { _, change -> comment = comment?.let(change) }
    }

    private fun storedComment() = """{"data":{"node":{"__typename":"IssueComment","id":"IC_1","author":null,
        "authorAssociation":"NONE","body":"$current","bodyHTML":"<p>current</p>","createdAt":"2026-01-01T12:00:00Z","lastEditedAt":null,
        "editor":null,"createdViaEmail":false,"viewerDidAuthor":false,"viewerCanReact":true,"reactionGroups":[],"isMinimized":false,
        "minimizedReason":null,"viewerCanMinimize":true,"viewerCanUnminimize":false,"viewerCanUpdate":true,"viewerCanDelete":true,
        "databaseId":1,"fullDatabaseId":"1","url":"","isPinned":false,"viewerCanPin":false,"viewerCanUnpin":false}}}"""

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
    fun checksTasksInTheTextGitHubHasNow() = runTest {
        current = "- [ ] one\\n- [x] two\\n\\nAdded by somebody else"
        controller(this).toggleTask(comment!!, index = 0, checked = true)!!.join()
        assertContains(requests.single(), """- [x] one\n- [x] two\n\nAdded by somebody else""")
    }

    @Test
    fun doesNotCheckAnotherTask() = runTest {
        current = "- [ ] zero\\n- [ ] one\\n- [x] two"
        controller(this).toggleTask(comment!!, index = 0, checked = true)!!.join()
        assertEquals(emptyList(), requests)
        assertEquals("- [ ] zero\n- [ ] one\n- [x] two", comment!!.body)
        assertEquals(1, messages.size)
    }

    @Test
    fun editingDoesNotReplaceTheTextOfOthers() = runTest {
        current = "Changed by somebody else"
        val controller = controller(this)
        var base = comment!!.body
        assertFailsWith<GitHubException.Conflict> { controller.edit(comment!!, "Mine", base) { base = it } }
        assertEquals(emptyList(), requests)
        assertEquals("Changed by somebody else", comment!!.body)
        assertFailsWith<GitHubException.Unexpected> { controller.edit(comment!!, "Mine", base) }
        assertContains(requests.single(), "Mine")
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
