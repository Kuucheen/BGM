package io.github.kuucheen.bettergithub.feature.discussions.detail

import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.CommentKind
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ThreadsTest {
    private fun reply(number: Int, isAnswer: Boolean = false) = ReplyUi(
        comment = CommentUi(
            id = "c$number",
            kind = CommentKind.DiscussionComment,
            author = ActorUi.Ghost,
            association = CommentAuthorAssociation.NONE,
            body = "Text $number",
            bodyHtml = "<p>Text $number</p>",
            createdAt = Instant.fromEpochSeconds(0),
            url = "",
            databaseId = number.toLong(),
        ),
        upvotes = Upvotes(1, hasUpvoted = false, canUpvote = true),
        isAnswer = isAnswer,
        canMarkAsAnswer = !isAnswer,
        canUnmarkAsAnswer = isAnswer,
    )

    private val thread = ThreadUi(reply(1), listOf(reply(2), reply(3, isAnswer = true)))

    @Test
    fun onlyOneCommentIsTheAnswer() {
        val changed = thread.withAnswer("c1")
        assertTrue(changed.top.isAnswer && changed.top.canUnmarkAsAnswer && !changed.top.canMarkAsAnswer)
        assertFalse(changed.replies.any { it.isAnswer })
        assertTrue(changed.replies.last().canMarkAsAnswer)
        assertEquals(thread, changed.withAnswer("c3"))
    }

    @Test
    fun deletedCommentsStayWhileTheyHaveReplies() {
        val deleted = thread.changeComment("c1") { null }
        assertTrue(deleted!!.top.isDeleted)
        assertEquals(2, deleted.replyCount)
        assertNull(ThreadUi(reply(1)).changeComment("c1") { null })
    }

    @Test
    fun deletedRepliesDisappear() {
        assertEquals(listOf("c3"), thread.changeComment("c2") { null }!!.replies.map { it.id })
    }

    @Test
    fun earlierRepliesComeFirst() {
        val shortened = thread.copy(hidden = 3, cursor = "now")
        val more = shortened.withEarlier(ThreadUi(reply(1), listOf(reply(8), reply(9)), hidden = 1, cursor = "before"))
        assertEquals(listOf("c8", "c9", "c2", "c3"), more.replies.map { it.id })
        assertEquals(5, more.replyCount)
        assertEquals("before", more.cursor)
    }

    @Test
    fun findsCommentsByTheNumberInLinks() {
        assertTrue(thread.contains(1) && thread.contains(3))
        assertFalse(thread.contains(4))
    }

    @Test
    fun upvotesCanBeTakenBack() {
        val upvotes = Upvotes(4, hasUpvoted = false, canUpvote = true)
        assertEquals(5, upvotes.toggled().count)
        assertEquals(upvotes, upvotes.toggled().toggled())
    }

    @Test
    fun pollsWithoutVotesHaveNoShares() {
        assertEquals(0f, PollOptionUi("a", "Yes", 0, isChosen = false).shareOf(0))
        assertEquals(0.25f, PollOptionUi("a", "Yes", 5, isChosen = false).shareOf(20))
    }
}
