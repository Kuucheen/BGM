package io.github.kuucheen.bettergithub.feature.pulls.review

import io.github.kuucheen.bettergithub.core.conversation.CommentController
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.ComposerState
import io.github.kuucheen.bettergithub.core.conversation.changeComment
import io.github.kuucheen.bettergithub.core.conversation.commentController
import io.github.kuucheen.bettergithub.core.conversation.composerState
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewEvent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullThreadsQuery
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** The review threads of a pull request and the review the user is writing. */
class ReviewModel(
    private val repo: RepoId,
    private val number: Int,
    private val github: GitHubClient,
    drafts: DraftStore,
) : ScreenModel() {
    private val requests = ReviewRequests(repo, number, github)

    val threads: Loader<PullThreads> = freshLoader { loadThreads() }

    /** Reactions, edits and so on for the comments in threads. */
    val comments: CommentController = commentController(github) { id, change ->
        threads.update { all -> all.copy(threads = all.threads.mapNotNull { it.changeComment(id, change) }) }
    }

    /** The text that is submitted together with the review. */
    val summary: ComposerState = composerState(drafts, "$repo#$number:review")

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits after everything that also changes the timeline, the reviewers or the merge box. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    private suspend fun loadThreads(): PullThreads {
        val threads = mutableListOf<ReviewThread>()
        var cursor: String? = null
        while (true) {
            val pull = github.query(PullThreadsQuery(repo.owner, repo.name, number, cursor)).repository?.pullRequest
                ?: throw GitHubException.NotFound()
            pull.reviewThreads.nodes.orEmpty().mapNotNullTo(threads) { it?.reviewThreadItem?.toThread() }
            cursor = pull.reviewThreads.pageInfo.endCursor.takeIf { pull.reviewThreads.pageInfo.hasNextPage }
                ?: return PullThreads(pull.id, threads, pull.reviews?.nodes?.firstOrNull()?.id)
        }
    }

    /**
     * Adds a comment to the pending review, which is started with [startReview] if there is none. Otherwise it is published
     * at once. Throws `GitHubException`, so that the editor can stay open.
     */
    suspend fun comment(headSha: String, target: CommentTarget, body: String, startReview: Boolean) = refreshIfItFails {
        val reviewId = reviewFor(headSha, startReview)
        if (reviewId != null) requests.addToReview(reviewId, target, body) else requests.addSingleComment(headSha, target, body)
        reloadThreads(published = reviewId == null)
    }

    /** Answers in a thread. See [comment]. */
    suspend fun reply(headSha: String, thread: ReviewThread, body: String, startReview: Boolean) = refreshIfItFails {
        val reviewId = reviewFor(headSha, startReview)
        requests.reply(thread, reviewId, body)
        reloadThreads(published = reviewId == null)
    }

    /** The reason can be a review that was started or submitted elsewhere. Then the next attempt works. */
    private suspend fun refreshIfItFails(block: suspend () -> Unit) = try {
        block()
    } catch (e: GitHubException) {
        threads.refresh()
        throw e
    }

    /** GitHub allows one pending review per person, and puts everything written meanwhile into it. */
    private suspend fun reviewFor(headSha: String, startReview: Boolean): String? {
        val current = threads.state.value.valueOrNull ?: throw GitHubException.Unexpected("The reviews haven't been loaded yet.")
        if (current.pendingReviewId != null || !startReview) return current.pendingReviewId
        val started = requests.startReview(current.pullId, headSha)
        threads.update { it.copy(pendingReviewId = started) }
        return started
    }

    private suspend fun reloadThreads(published: Boolean) {
        threads.reload()
        if (published) _changes.emit(Unit)
    }

    fun setResolved(thread: ReviewThread, resolved: Boolean) {
        val set = { value: Boolean ->
            change(thread.id) { it.copy(isResolved = value, canResolve = !value, canUnresolve = value, resolvedBy = null) }
        }
        set(resolved)
        action("resolve:${thread.id}", onError = { set(!resolved) }) {
            requests.setResolved(thread.id, resolved)
            _changes.emit(Unit)
        }
    }

    /** Throws `GitHubException`, so that the sheet can stay open and keep the text. */
    suspend fun submit(headSha: String, event: PullRequestReviewEvent, body: String) = refreshIfItFails {
        val current = threads.state.value.valueOrNull ?: throw GitHubException.Unexpected("The reviews haven't been loaded yet.")
        requests.submit(current.pullId, current.pendingReviewId, headSha, event, body.trim().ifEmpty { null })
        reloadThreads(published = true)
    }

    fun discard(reviewId: String) = action("discard") {
        requests.discard(reviewId)
        summary.discard()
        threads.reload()
    }

    fun dismiss(reviewId: String, message: String) = action("dismiss:$reviewId") {
        requests.dismiss(reviewId, message)
        _changes.emit(Unit)
    }

    fun commitSuggestion(
        head: PullHead,
        thread: ReviewThread,
        comment: CommentUi,
        suggestion: String,
    ) = action("suggestion:${comment.id}") {
        requests.commitSuggestion(head, thread, comment, suggestion)
        showMessage("The suggestion was committed")
        reloadThreads(published = true)
    }

    private fun change(threadId: String, change: (ReviewThread) -> ReviewThread) =
        threads.update { all -> all.copy(threads = all.threads.map { if (it.id == threadId) change(it) else it }) }
}
