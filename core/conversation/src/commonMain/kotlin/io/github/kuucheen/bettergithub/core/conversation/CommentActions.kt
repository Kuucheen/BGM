package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.graphql.AddCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.AddReactionMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.DeleteDiscussionCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.DeleteIssueCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.DeleteReviewCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.DeleteReviewMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.LockConversationMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.MinimizeCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.PinIssueCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.RemoveReactionMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SavedRepliesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.UnlockConversationMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UnminimizeCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UnpinIssueCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateDiscussionBodyMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateDiscussionCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateIssueBodyMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateIssueCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdatePullRequestBodyMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateReviewCommentMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateReviewMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UpdateSubscriptionMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.CommentFields
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.LockReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReportedContentClassifiers
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.core.ui.Reaction

/** A text the user keeps on github.com/settings/replies for using it again. */
@Immutable
data class SavedReply(val id: String, val title: String, val body: String)

/**
 * Everything that can be done with comments and conversations on GitHub. All functions throw `GitHubException`.
 *
 * To also update the screen use [CommentController], which calls this class.
 */
class CommentActions(private val github: GitHubClient) {
    /** Comments on an issue or pull request. Discussions have their own mutation because of replies. */
    suspend fun add(subjectId: String, body: String): CommentUi =
        github.mutate(AddCommentMutation(subjectId, body)).addComment?.commentEdge?.node?.commentFields.orMissing()

    /** Changes the text and returns the comment with its newly rendered HTML. */
    suspend fun update(comment: CommentUi, body: String): CommentUi {
        val id = comment.id
        val fields = when (comment.kind) {
            CommentKind.Issue -> github.mutate(UpdateIssueBodyMutation(id, body)).updateIssue?.issue?.commentFields
            CommentKind.PullRequest -> github.mutate(UpdatePullRequestBodyMutation(id, body)).updatePullRequest?.pullRequest?.commentFields
            CommentKind.Discussion -> github.mutate(UpdateDiscussionBodyMutation(id, body)).updateDiscussion?.discussion?.commentFields
            CommentKind.IssueComment -> github.mutate(UpdateIssueCommentMutation(id, body)).updateIssueComment?.issueComment?.commentFields
            CommentKind.Review -> github.mutate(UpdateReviewMutation(id, body)).updatePullRequestReview?.pullRequestReview?.commentFields
            CommentKind.ReviewComment ->
                github.mutate(UpdateReviewCommentMutation(id, body)).updatePullRequestReviewComment?.pullRequestReviewComment?.commentFields
            CommentKind.DiscussionComment ->
                github.mutate(UpdateDiscussionCommentMutation(id, body)).updateDiscussionComment?.comment?.commentFields
            CommentKind.CommitComment -> throw GitHubException.Validation("Comments on commits can only be edited on github.com.")
        }
        return fields.orMissing()
    }

    suspend fun delete(comment: CommentUi) {
        when (comment.kind) {
            CommentKind.IssueComment -> github.mutate(DeleteIssueCommentMutation(comment.id))
            CommentKind.Review -> github.mutate(DeleteReviewMutation(comment.id))
            CommentKind.ReviewComment -> github.mutate(DeleteReviewCommentMutation(comment.id))
            CommentKind.DiscussionComment -> github.mutate(DeleteDiscussionCommentMutation(comment.id))
            else -> throw GitHubException.Validation("This can't be deleted here.")
        }
    }

    /** Hides a comment. [id] is the comment's node id, as for all functions below. */
    suspend fun minimize(id: String, reason: ReportedContentClassifiers) {
        github.mutate(MinimizeCommentMutation(id, reason))
    }

    suspend fun unminimize(id: String) {
        github.mutate(UnminimizeCommentMutation(id))
    }

    suspend fun pin(id: String) {
        github.mutate(PinIssueCommentMutation(id))
    }

    suspend fun unpin(id: String) {
        github.mutate(UnpinIssueCommentMutation(id))
    }

    /** Works on everything that has reactions, including issues and discussions themselves. */
    suspend fun addReaction(id: String, reaction: Reaction) {
        github.mutate(AddReactionMutation(id, reaction.content))
    }

    suspend fun removeReaction(id: String, reaction: Reaction) {
        github.mutate(RemoveReactionMutation(id, reaction.content))
    }

    /** Lets only people with write access comment on the issue, pull request or discussion [subjectId]. */
    suspend fun lock(subjectId: String, reason: LockReason?) {
        github.mutate(LockConversationMutation(subjectId, reason))
    }

    suspend fun unlock(subjectId: String) {
        github.mutate(UnlockConversationMutation(subjectId))
    }

    suspend fun subscribe(subjectId: String) = setSubscription(subjectId, SubscriptionState.SUBSCRIBED)

    suspend fun unsubscribe(subjectId: String) = setSubscription(subjectId, SubscriptionState.UNSUBSCRIBED)

    /** Needs the token scope `read:user`. */
    suspend fun savedReplies(): List<SavedReply> =
        github.query(SavedRepliesQuery(null)).viewer.savedReplies?.nodes.orEmpty().filterNotNull().map { SavedReply(it.id, it.title, it.body) }

    private suspend fun setSubscription(subjectId: String, state: SubscriptionState) {
        github.mutate(UpdateSubscriptionMutation(subjectId, state))
    }

    private fun CommentFields?.orMissing(): CommentUi =
        this?.toUi() ?: throw GitHubException.Unexpected("GitHub didn't return the comment. Refresh to see if it was saved.")
}

/** The reasons github.com offers for hiding a comment, in its order. */
val HIDE_REASONS: List<Pair<ReportedContentClassifiers, String>> = listOf(
    ReportedContentClassifiers.SPAM to "Spam",
    ReportedContentClassifiers.ABUSE to "Abuse",
    ReportedContentClassifiers.OFF_TOPIC to "Off topic",
    ReportedContentClassifiers.OUTDATED to "Outdated",
    ReportedContentClassifiers.DUPLICATE to "Duplicate",
    ReportedContentClassifiers.RESOLVED to "Resolved",
    ReportedContentClassifiers.LOW_QUALITY to "Low quality",
)

/** The reasons github.com offers for locking a conversation. Null means no reason is given. */
val LOCK_REASONS: List<Pair<LockReason?, String>> = listOf(
    null to "No reason",
    LockReason.OFF_TOPIC to "Off-topic",
    LockReason.TOO_HEATED to "Too heated",
    LockReason.RESOLVED to "Resolved",
    LockReason.SPAM to "Spam",
)
