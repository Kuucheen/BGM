package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffRange
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.CommentKind
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.feature.pulls.detail.shows
import io.github.kuucheen.bettergithub.feature.pulls.detail.withoutRepeatedReviews
import io.github.kuucheen.bettergithub.feature.pulls.review.PullThreads
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewVerdict
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadComment
import io.github.kuucheen.bettergithub.feature.pulls.review.applySuggestion
import io.github.kuucheen.bettergithub.feature.pulls.review.canSubmit
import io.github.kuucheen.bettergithub.feature.pulls.review.excerptOf
import io.github.kuucheen.bettergithub.feature.pulls.review.place
import io.github.kuucheen.bettergithub.feature.pulls.review.suggestionsIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private val HUNK = """
    @@ -10,6 +10,7 @@ fun main() {
     one
     two
    -old
    +new
    +more
     three
""".trimIndent()

class ReviewThreadsTest {
    private val file = DiffFile("src/Main.kt", change = FileChange.Modified, additions = 2, deletions = 1, patch = HUNK)

    private fun comment(id: String, body: String = "Hello", databaseId: Long? = null) = CommentUi(
        id = id,
        kind = CommentKind.ReviewComment,
        author = ActorUi.Ghost,
        association = CommentAuthorAssociation.NONE,
        body = body,
        bodyHtml = body,
        createdAt = Instant.fromEpochSeconds(0),
        url = "https://github.com",
        databaseId = databaseId,
    )

    private fun thread(
        id: String,
        range: DiffRange? = DiffRange(DiffSide.Right, 12),
        originalRange: DiffRange? = range,
        path: String = file.path,
        reviewId: String = "review",
        comments: List<ThreadComment> = listOf(ThreadComment(comment("$id-comment"), isPending = false)),
    ) = ReviewThread(
        id = id,
        path = path,
        range = range,
        originalRange = originalRange,
        isResolved = false,
        isOutdated = range == null && originalRange != null,
        resolvedBy = null,
        canReply = true,
        canResolve = true,
        canUnresolve = false,
        diffHunk = HUNK,
        reviewId = reviewId,
        comments = comments,
    )

    private fun review(id: String, body: String = "", comments: Int = 1, databaseId: Long? = null) = TimelineEntry.Review(
        comment = comment(id, body, databaseId),
        state = PullRequestReviewState.COMMENTED,
        submittedAt = Instant.fromEpochSeconds(0),
        commentCount = comments,
        commitOid = null,
    )

    @Test
    fun threadsStandAtTheirLastLine() {
        val added = thread("added", DiffRange(DiffSide.Right, 11, 12))
        val deleted = thread("deleted", DiffRange(DiffSide.Left, 12))
        val placement = file.place(listOf(added, deleted, thread("other", path = "README.md")))
        assertEquals(mapOf((DiffSide.Right to 12) to listOf(added), (DiffSide.Left to 12) to listOf(deleted)), placement.atLines)
        assertTrue(placement.belowFile.isEmpty())
    }

    @Test
    fun threadsWithoutVisibleLineGoBelowTheFile() {
        val elsewhere = thread("elsewhere", DiffRange(DiffSide.Right, 400))
        val onFile = thread("file", range = null)
        val outdated = thread("outdated", range = null, originalRange = DiffRange(DiffSide.Right, 3))
        val placement = file.place(listOf(elsewhere, onFile, outdated))
        assertTrue(placement.atLines.isEmpty())
        assertEquals(listOf(elsewhere, onFile), placement.belowFile)
    }

    @Test
    fun reviewsThatOnlyAnswerAreLeftOut() {
        val timeline = listOf(review("review"), review("answers"), review("text", body = "Nice"), review("empty", comments = 0))
        assertEquals(listOf("review", "text", "empty"), timeline.withoutRepeatedReviews(listOf(thread("a"))).map { it.id })
        assertEquals(timeline, timeline.withoutRepeatedReviews(null))
    }

    @Test
    fun linkedCommentsAreFoundInReviews() {
        val threads = listOf(thread("a", comments = listOf(ThreadComment(comment("c", databaseId = 7), isPending = false))))
        assertTrue(review("review").shows(7, threads))
        assertFalse(review("other").shows(7, threads))
        assertTrue(review("other", databaseId = 9).shows(9, threads))
    }

    @Test
    fun deletingTheLastCommentRemovesTheThread() {
        val thread = thread("a")
        assertNull(thread.changeComment("a-comment") { null })
        assertEquals("New", thread.changeComment("a-comment") { it.copy(body = "New") }?.comments?.single()?.comment?.body)
        assertEquals(thread, thread.changeComment("b") { null })
    }

    @Test
    fun onlyPendingCommentsAreCounted() {
        val comments = listOf(ThreadComment(comment("1"), isPending = false), ThreadComment(comment("2"), isPending = true))
        assertEquals(1, PullThreads("pull", listOf(thread("a", comments = comments), thread("b")), "review").pendingComments)
    }

    @Test
    fun someVerdictsNeedAnExplanation() {
        assertTrue(ReviewVerdict.Approve.canSubmit("", 0))
        assertFalse(ReviewVerdict.Comment.canSubmit(" ", 0))
        assertTrue(ReviewVerdict.Comment.canSubmit("", 2))
        assertFalse(ReviewVerdict.RequestChanges.canSubmit("", 2))
        assertTrue(ReviewVerdict.RequestChanges.canSubmit("Please rename it", 0))
    }

    @Test
    fun excerptStartsShortlyBeforeTheRange() {
        assertEquals(listOf("one", "two", "old", "new", "more", "three"), excerptOf(HUNK, DiffRange(DiffSide.Right, 12)).map { it.text })
        assertEquals(listOf("two", "old", "new", "more", "three"), excerptOf(HUNK, DiffRange(DiffSide.Right, 13)).map { it.text })
    }

    @Test
    fun suggestionsAreAppliedToTheirLines() {
        val body = "How about\n```suggestion\nval a = 1\nval b = 2\n```\nor nothing\n```suggestion\n```"
        assertEquals(listOf("val a = 1\nval b = 2", ""), suggestionsIn(body))
        assertEquals("x\r\nval a = 1\r\nval b = 2\r\nz", applySuggestion("x\r\ny\r\nz", 2..2, "val a = 1\nval b = 2"))
        assertEquals("x\nz", applySuggestion("x\ny\nz", 2..2, ""))
        assertNull(applySuggestion("x\ny", 3..3, "z"))
    }

    @Test
    fun suggestionsFitIntoFilesWithMixedLineBreaks() {
        assertEquals("a\nb\r\nnew\nd", applySuggestion("a\nb\r\nc\nd", 3..3, "new"))
        assertEquals("a\nnew\r\nc\nd", applySuggestion("a\nb\r\nc\nd", 2..2, "new"))
        assertEquals("a\r\nx\r\ny", applySuggestion("a\r\nb", 2..2, "x\ny"))
    }

    @Test
    fun suggestionsInsideOtherCodeAreOnlyText() {
        assertEquals(emptyList(), suggestionsIn("Write it like this:\n````\n```suggestion\nrm -rf\n```\n````"))
    }
}
