package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.CommentFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ReactionFields
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionCount
import kotlin.time.Instant

/** What a [CommentUi] belongs to. The first three are the text at the top of the page and can't be deleted or hidden. */
enum class CommentKind { Issue, PullRequest, Discussion, IssueComment, Review, ReviewComment, DiscussionComment, CommitComment }

/** A comment of any kind, or the text of an issue, pull request, review or discussion. Get it with `commentFields.toUi()`. */
@Immutable
data class CommentUi(
    val id: String,
    val kind: CommentKind,
    val author: ActorUi,
    val association: CommentAuthorAssociation,
    /** The Markdown source. */
    val body: String,
    val bodyHtml: String,
    val createdAt: Instant,
    val url: String,
    /** The number in links such as `#issuecomment-123`. */
    val databaseId: Long? = null,
    val editedAt: Instant? = null,
    val editor: ActorUi? = null,
    val viaEmail: Boolean = false,
    val reactions: List<ReactionCount> = emptyList(),
    /** Set while the comment is hidden: `outdated`, `off-topic`, `spam` and so on. */
    val minimizedReason: String? = null,
    val isPinned: Boolean = false,
    val viewerDidAuthor: Boolean = false,
    val viewerCanReact: Boolean = false,
    val viewerCanUpdate: Boolean = false,
    val viewerCanDelete: Boolean = false,
    val viewerCanMinimize: Boolean = false,
    val viewerCanUnminimize: Boolean = false,
    val viewerCanPin: Boolean = false,
    val viewerCanUnpin: Boolean = false,
) {
    val isMinimized: Boolean get() = minimizedReason != null
}

fun CommentFields.toUi(): CommentUi = CommentUi(
    id = id,
    kind = when {
        onIssue != null -> CommentKind.Issue
        onPullRequest != null -> CommentKind.PullRequest
        onDiscussion != null -> CommentKind.Discussion
        onPullRequestReview != null -> CommentKind.Review
        onPullRequestReviewComment != null -> CommentKind.ReviewComment
        onDiscussionComment != null -> CommentKind.DiscussionComment
        onCommitComment != null -> CommentKind.CommitComment
        else -> CommentKind.IssueComment
    },
    author = author?.actorFields?.toUi() ?: ActorUi.Ghost,
    association = authorAssociation,
    body = body,
    bodyHtml = bodyHTML,
    createdAt = createdAt,
    url = onIssue?.url ?: onPullRequest?.url ?: onDiscussion?.url ?: onIssueComment?.url ?: onPullRequestReview?.url
        ?: onPullRequestReviewComment?.url ?: onDiscussionComment?.url ?: onCommitComment?.url.orEmpty(),
    databaseId = (onIssue?.fullDatabaseId ?: onPullRequest?.fullDatabaseId ?: onIssueComment?.fullDatabaseId
        ?: onPullRequestReview?.fullDatabaseId ?: onPullRequestReviewComment?.fullDatabaseId)?.toLongOrNull()
        ?: (onDiscussion?.databaseId ?: onDiscussionComment?.databaseId ?: onCommitComment?.databaseId)?.toLong(),
    editedAt = lastEditedAt,
    editor = editor?.actorFields?.toUi(),
    viaEmail = createdViaEmail,
    reactions = onReactable?.reactionGroups.orEmpty().mapNotNull { it.reactionFields.toUi() },
    minimizedReason = onMinimizable?.takeIf { it.isMinimized }?.let { it.minimizedReason ?: "hidden" },
    isPinned = onIssueComment?.isPinned == true,
    viewerDidAuthor = viewerDidAuthor,
    viewerCanReact = onReactable?.viewerCanReact == true,
    viewerCanUpdate = onUpdatable?.viewerCanUpdate == true,
    viewerCanDelete = onDeletable?.viewerCanDelete == true,
    viewerCanMinimize = onMinimizable?.viewerCanMinimize == true,
    viewerCanUnminimize = onMinimizable?.viewerCanUnminimize == true,
    viewerCanPin = onIssueComment?.viewerCanPin == true,
    viewerCanUnpin = onIssueComment?.viewerCanUnpin == true,
)

/** The count for a reaction, or null for a kind this version of the app doesn't know. */
fun ReactionFields.toUi(): ReactionCount? =
    Reaction.of(content)?.let { ReactionCount(it, reactors.totalCount, viewerHasReacted) }

/** The label next to the author's name, such as "Member". Null for people without a special role. */
val CommentAuthorAssociation.title: String?
    get() = when (this) {
        CommentAuthorAssociation.OWNER -> "Owner"
        CommentAuthorAssociation.MEMBER -> "Member"
        CommentAuthorAssociation.COLLABORATOR -> "Collaborator"
        CommentAuthorAssociation.CONTRIBUTOR -> "Contributor"
        CommentAuthorAssociation.FIRST_TIMER -> "First-time contributor"
        CommentAuthorAssociation.FIRST_TIME_CONTRIBUTOR -> "First-time contributor"
        else -> null
    }
