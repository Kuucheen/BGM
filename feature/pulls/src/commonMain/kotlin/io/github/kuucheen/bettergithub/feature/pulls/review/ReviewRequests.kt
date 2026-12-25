package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.runtime.Immutable
import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.code.DiffRange
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.AddPullRequestReviewThreadInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommitMessage
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommittableBranch
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateCommitOnBranchInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiffSide as GitHubSide
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileAddition
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileChanges
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewEvent
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewThreadSubjectType
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.pulls.graphql.AddReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.AddReviewThreadMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.CommitSuggestionMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.DiscardReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.DismissReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ReplyToThreadMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ResolveThreadMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.StartReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.SubmitReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.UnresolveThreadMutation
import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable

/** What a new comment is about: some lines of a file, or all of it when [range] is null. */
@Immutable
data class CommentTarget(val path: String, val range: DiffRange?)

/** Where the commits of a pull request come from. [repo] is null when the fork was deleted. */
@Immutable
data class PullHead(val repo: RepoId?, val branch: String, val sha: String)

@Serializable
private class UserResponse(val id: Long, val login: String)

/** The requests behind reviews and their comments. All functions throw `GitHubException`. */
class ReviewRequests(private val repo: RepoId, private val number: Int, private val github: GitHubClient) {

    suspend fun startReview(pullId: String, headSha: String): String =
        github.mutate(StartReviewMutation(pullId, headSha)).addPullRequestReview?.pullRequestReview?.id
            ?: throw GitHubException.Unexpected("GitHub didn't return the new review.")

    /** Adds a comment that stays invisible for others until the review is submitted. */
    suspend fun addToReview(reviewId: String, target: CommentTarget, body: String) {
        val range = target.range
        val side = range?.side?.toGitHub()
        github.mutate(
            AddReviewThreadMutation(
                AddPullRequestReviewThreadInput(
                    pullRequestReviewId = Optional.present(reviewId),
                    path = Optional.present(target.path),
                    body = body,
                    line = Optional.presentIfNotNull(range?.endLine),
                    side = Optional.presentIfNotNull(side),
                    startLine = Optional.presentIfNotNull(range?.multiLineStart),
                    startSide = Optional.presentIfNotNull(side.takeIf { range?.multiLineStart != null }),
                    subjectType = Optional.present(range.subjectType),
                ),
            ),
        )
    }

    /** Publishes a single comment right away. GraphQL can only add comments to a review. */
    suspend fun addSingleComment(headSha: String, target: CommentTarget, body: String) {
        val range = target.range
        val side = range?.side?.toGitHub()?.name
        github.post<Unit>(
            "/repos/$repo/pulls/$number/comments",
            jsonBody(
                "body" to body,
                "commit_id" to headSha,
                "path" to target.path,
                "line" to range?.endLine,
                "side" to side,
                "start_line" to range?.multiLineStart,
                "start_side" to side.takeIf { range?.multiLineStart != null },
                "subject_type" to range.subjectType.name.lowercase(),
            ),
        )
    }

    /** With a [reviewId] the reply is published together with that review, otherwise at once. */
    suspend fun reply(thread: ReviewThread, reviewId: String?, body: String) {
        val firstComment = thread.comments.first().comment.databaseId
        if (reviewId != null || firstComment == null) {
            github.mutate(ReplyToThreadMutation(thread.id, reviewId, body))
        } else {
            github.post<Unit>("/repos/$repo/pulls/$number/comments/$firstComment/replies", jsonBody("body" to body))
        }
    }

    suspend fun setResolved(threadId: String, resolved: Boolean) {
        github.mutate(if (resolved) ResolveThreadMutation(threadId) else UnresolveThreadMutation(threadId))
    }

    suspend fun submit(pullId: String, pendingReviewId: String?, headSha: String, event: PullRequestReviewEvent, body: String?) {
        github.mutate(
            if (pendingReviewId != null) SubmitReviewMutation(pendingReviewId, event, body)
            else AddReviewMutation(pullId, headSha, event, body),
        )
    }

    suspend fun discard(reviewId: String) {
        github.mutate(DiscardReviewMutation(reviewId))
    }

    suspend fun dismiss(reviewId: String, message: String) {
        github.mutate(DismissReviewMutation(reviewId, message))
    }

    /** Commits a suggested change to the branch of the pull request. GitHub has no request for this, so the file is edited here. */
    suspend fun commitSuggestion(head: PullHead, thread: ReviewThread, comment: CommentUi, suggestion: String) {
        val range = thread.range ?: throw GitHubException.Validation("This suggestion is outdated.")
        val headRepo = head.repo ?: throw GitHubException.NotFound("The repository of this branch no longer exists.")
        val content = github.getText("/repos/$headRepo/contents/${thread.path.encodePath()}", "ref" to head.sha)
        // Whatever couldn't be read as UTF-8 would be destroyed by writing it back.
        if ('\uFFFD' in content) throw GitHubException.Validation("This file isn't stored as UTF-8. Commit the suggestion on github.com.")
        val changed = applySuggestion(content, range.startLine..range.endLine, suggestion)
            ?: throw GitHubException.Validation("The lines of this suggestion no longer exist.")
        github.mutate(
            CommitSuggestionMutation(
                CreateCommitOnBranchInput(
                    branch = CommittableBranch(
                        repositoryNameWithOwner = Optional.present("$headRepo"),
                        branchName = Optional.present(head.branch),
                    ),
                    expectedHeadOid = head.sha,
                    message = CommitMessage(
                        headline = "Apply suggestion from @${comment.author.login}",
                        body = Optional.presentIfNotNull(if (comment.viewerDidAuthor) null else coAuthorLine(comment.author.login)),
                    ),
                    fileChanges = Optional.present(
                        FileChanges(
                            additions = Optional.present(listOf(FileAddition(thread.path, Base64.encode(changed.encodeToByteArray())))),
                        ),
                    ),
                ),
            ),
        )
    }

    /** Credits the author of the suggestion like github.com does. The commit is worth more than the credit, so errors don't matter. */
    private suspend fun coAuthorLine(login: String): String? = try {
        val user = github.get<UserResponse>("/users/${login.encodeSegment()}")
        "Co-authored-by: ${user.login} <${user.id}+${user.login}@users.noreply.github.com>"
    } catch (_: GitHubException) {
        null
    }

    private val DiffRange.multiLineStart: Int? get() = startLine.takeIf { it != endLine }

    private val DiffRange?.subjectType
        get() = if (this == null) PullRequestReviewThreadSubjectType.FILE else PullRequestReviewThreadSubjectType.LINE

    private fun DiffSide.toGitHub() = if (this == DiffSide.Left) GitHubSide.LEFT else GitHubSide.RIGHT
}
