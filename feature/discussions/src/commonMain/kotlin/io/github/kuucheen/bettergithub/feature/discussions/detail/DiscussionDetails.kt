package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.SubjectMetadata
import io.github.kuucheen.bettergithub.core.conversation.SubjectPermissions
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionCloseReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.DiscussionDetailsQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.PollFields
import io.github.kuucheen.bettergithub.feature.discussions.toUi

/** Everything on the page of a discussion except for the comments, which are loaded in pages. */
@Immutable
data class DiscussionDetails(
    val title: String,
    val url: String,
    val category: CategoryUi,
    val body: CommentUi,
    val upvotes: Upvotes,
    /** Labels, subscription and lock. Discussions have nothing else of it. */
    val metadata: SubjectMetadata,
    val isClosed: Boolean,
    val closeReason: DiscussionCloseReason?,
    val poll: PollUi?,
    val answer: ReplyUi?,
    val commentCount: Int,
    val permissions: DiscussionPermissions,
    /** Why the viewer can't comment, or null if they can. */
    val lockedText: String?,
) {
    val id: String get() = metadata.subject.id
    val repo: RepoId get() = metadata.subject.repo
}

/** What the viewer may do, apart from what is in [SubjectMetadata.permissions]. */
@Immutable
data class DiscussionPermissions(
    val canClose: Boolean,
    val canReopen: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    /** Pinning and transferring. */
    val canMaintain: Boolean,
)

@Immutable
data class Upvotes(val count: Int, val hasUpvoted: Boolean, val canUpvote: Boolean) {
    fun toggled() = copy(count = if (hasUpvoted) count - 1 else count + 1, hasUpvoted = !hasUpvoted)
}

@Immutable
data class PollUi(
    val question: String,
    val options: List<PollOptionUi>,
    val votes: Int,
    val canVote: Boolean,
    val hasVoted: Boolean,
)

@Immutable
data class PollOptionUi(val id: String, val text: String, val votes: Int, val isChosen: Boolean) {
    /** Between 0 and 1. */
    fun shareOf(total: Int): Float = if (total == 0) 0f else votes.toFloat() / total
}

internal fun DiscussionDetailsQuery.Repository.toDetails(): DiscussionDetails? {
    val data = discussion ?: return null
    val canWrite = !isArchived && viewerPermission in WRITERS
    return DiscussionDetails(
        title = data.title,
        url = data.url,
        category = data.category.categoryFields.toUi(),
        body = data.commentFields.toUi(),
        upvotes = Upvotes(data.upvoteCount, data.viewerHasUpvoted, data.viewerCanUpvote),
        metadata = SubjectMetadata(
            subject = SubjectRef(data.id, RepoId(owner.login, name), data.number, SubjectKind.Discussion),
            permissions = SubjectPermissions(canLabel = data.viewerCanLabel, canLock = canWrite, canSubscribe = data.viewerCanSubscribe),
            labels = data.labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
            isSubscribed = data.viewerSubscription == SubscriptionState.SUBSCRIBED,
            isLocked = data.locked,
            lockReason = data.activeLockReason,
        ),
        isClosed = data.closed,
        closeReason = when (data.stateReason) {
            DiscussionStateReason.RESOLVED -> DiscussionCloseReason.RESOLVED
            DiscussionStateReason.OUTDATED -> DiscussionCloseReason.OUTDATED
            DiscussionStateReason.DUPLICATE -> DiscussionCloseReason.DUPLICATE
            else -> null
        },
        poll = data.poll?.pollFields?.toUi(),
        answer = data.answer?.replyFields?.toUi(),
        commentCount = data.comments.totalCount,
        permissions = DiscussionPermissions(
            canClose = !data.closed && data.viewerCanClose,
            canReopen = data.closed && data.viewerCanReopen,
            canEdit = data.viewerCanUpdate,
            canDelete = data.viewerCanDelete,
            canMaintain = canWrite,
        ),
        lockedText = when {
            isArchived -> "This repository is archived, so nobody can comment."
            data.locked && !canWrite -> "This conversation has been locked and limited to collaborators."
            else -> null
        },
    )
}

internal fun PollFields.toUi() = PollUi(
    question = question,
    options = options?.nodes.orEmpty().filterNotNull().map { PollOptionUi(it.id, it.option, it.totalVoteCount, it.viewerHasVoted) },
    votes = totalVoteCount,
    canVote = viewerCanVote,
    hasVoted = viewerHasVoted,
)

private val WRITERS = setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)
