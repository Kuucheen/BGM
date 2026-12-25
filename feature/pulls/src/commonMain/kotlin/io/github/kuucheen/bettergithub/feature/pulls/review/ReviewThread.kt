package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffRange
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.contains
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiffSide as GitHubSide
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewCommentState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewThreadSubjectType
import io.github.kuucheen.bettergithub.feature.pulls.graphql.fragment.ReviewThreadItem

/** A conversation about some lines of a file, or about the file as a whole. */
@Immutable
data class ReviewThread(
    val id: String,
    val path: String,
    /** The lines in the current diff. Null when they no longer exist, and for comments on the whole file. */
    val range: DiffRange?,
    /** The lines when the first comment was written. */
    val originalRange: DiffRange?,
    val isResolved: Boolean,
    val isOutdated: Boolean,
    val resolvedBy: String?,
    val canReply: Boolean,
    val canResolve: Boolean,
    val canUnresolve: Boolean,
    /** The part of the diff above the comment. */
    val diffHunk: String,
    /** The review it started in. */
    val reviewId: String?,
    val comments: List<ThreadComment>,
) {
    val isOnFile: Boolean get() = originalRange == null

    fun changeComment(id: String, change: (CommentUi) -> CommentUi?): ReviewThread? {
        if (comments.none { it.comment.id == id }) return this
        val changed = comments.mapNotNull { entry ->
            if (entry.comment.id == id) change(entry.comment)?.let { entry.copy(comment = it) } else entry
        }
        return if (changed.isEmpty()) null else copy(comments = changed)
    }
}

/** A comment in a thread. Only the viewer sees it while it is [isPending]. */
@Immutable
data class ThreadComment(val comment: CommentUi, val isPending: Boolean)

/** All review threads of a pull request, with the review the viewer has started but not submitted. */
@Immutable
data class PullThreads(val pullId: String, val threads: List<ReviewThread>, val pendingReviewId: String?) {
    val pendingComments: Int get() = threads.sumOf { thread -> thread.comments.count { it.isPending } }
}

fun ReviewThreadItem.toThread(): ReviewThread? {
    val comments = comments.nodes.orEmpty().mapNotNull { it?.reviewThreadComment }
    val first = comments.firstOrNull() ?: return null
    val isOnFile = subjectType == PullRequestReviewThreadSubjectType.FILE
    return ReviewThread(
        id = id,
        path = path,
        range = if (isOnFile || isOutdated) null else rangeOf(diffSide, startDiffSide, startLine, line),
        originalRange = if (isOnFile) null else rangeOf(diffSide, startDiffSide, originalStartLine, originalLine ?: line),
        isResolved = isResolved,
        isOutdated = isOutdated,
        resolvedBy = resolvedBy?.login,
        canReply = viewerCanReply,
        canResolve = viewerCanResolve,
        canUnresolve = viewerCanUnresolve,
        diffHunk = first.diffHunk,
        reviewId = first.pullRequestReview?.id,
        comments = comments.map { ThreadComment(it.commentFields.toUi(), it.state == PullRequestReviewCommentState.PENDING) },
    )
}

/** Ranges that start with deleted and end with added lines are cut to the side they end on. */
private fun rangeOf(side: GitHubSide, startSide: GitHubSide?, start: Int?, end: Int?): DiffRange? = end?.let {
    val first = start?.takeIf { _ -> startSide == null || startSide == side } ?: it
    DiffRange(if (side == GitHubSide.LEFT) DiffSide.Left else DiffSide.Right, minOf(first, it), it)
}

/** `Line 12` or `Lines R10 to R12`, as github.com writes it. */
fun DiffRange.describe(): String {
    val letter = if (side == DiffSide.Left) "L" else "R"
    return if (startLine == endLine) "line $letter$endLine" else "lines $letter$startLine to $letter$endLine"
}

/** Where the threads of one file are shown in its diff. */
@Immutable
class ThreadPlacement(val atLines: Map<Pair<DiffSide, Int>, List<ReviewThread>>, val belowFile: List<ReviewThread>)

/** Threads on lines the diff doesn't contain, and those about the whole file, go below it. Outdated ones only show in the conversation. */
fun DiffFile.place(threads: List<ReviewThread>): ThreadPlacement {
    val (onLines, others) = threads.filter { it.path == path && (it.range != null || it.isOnFile) }
        .partition { thread -> thread.range?.let { contains(it.side, it.endLine) } == true }
    return ThreadPlacement(onLines.groupBy { it.range!!.side to it.range.endLine }, others)
}

/**
 * True when a review consists only of replies to older threads. Those are already shown there, so the review itself
 * would be an entry without content.
 */
fun TimelineEntry.Review.isOnlyReplies(threads: List<ReviewThread>): Boolean =
    state == PullRequestReviewState.COMMENTED && comment.body.isBlank() && commentCount > 0 && threads.none { it.reviewId == id }
