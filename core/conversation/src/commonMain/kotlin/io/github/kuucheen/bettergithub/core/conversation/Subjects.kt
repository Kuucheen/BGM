package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.CommitReference
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueReference
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueTypeFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.LabelFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.MilestoneFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.PullReference
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.SubjectReference
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueTypeColor
import io.github.kuucheen.bettergithub.core.network.graphql.type.MilestoneState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import kotlin.time.Instant

enum class SubjectKind { Issue, PullRequest, Discussion }

/** Identifies the issue, pull request or discussion a conversation is about. [id] is its GraphQL node id. */
@Immutable
data class SubjectRef(val id: String, val repo: RepoId, val number: Int, val kind: SubjectKind)

/** An issue or pull request that is mentioned or linked somewhere else. */
@Immutable
data class LinkedSubject(
    val id: String,
    val repo: RepoId,
    val number: Int,
    val title: String,
    val url: String,
    val state: SubjectState,
    val isPullRequest: Boolean,
    val isPrivate: Boolean = false,
) {
    val route: Route get() = if (isPullRequest) Route.Pull(repo, number) else Route.Issue(repo, number)
}

fun IssueReference.toUi() = LinkedSubject(
    id = id,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    url = url,
    state = issueSubjectState(issueState, issueStateReason),
    isPullRequest = false,
    isPrivate = repository.isPrivate,
)

fun PullReference.toUi() = LinkedSubject(
    id = id,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    url = url,
    state = pullSubjectState(pullState, isDraft, isInMergeQueue),
    isPullRequest = true,
    isPrivate = repository.isPrivate,
)

/** Null when the viewer may not see the issue or pull request. */
fun SubjectReference.toUi(): LinkedSubject? = onIssue?.issueReference?.toUi() ?: onPullRequest?.pullReference?.toUi()

/** The state to show for an issue. Issues closed as duplicate or not planned are gray instead of purple. */
fun issueSubjectState(state: IssueState, reason: IssueStateReason?): SubjectState = when {
    state != IssueState.CLOSED -> SubjectState.IssueOpen
    reason == IssueStateReason.NOT_PLANNED || reason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
    else -> SubjectState.IssueClosed
}

fun pullSubjectState(state: PullRequestState, isDraft: Boolean, isQueued: Boolean = false): SubjectState = when {
    state == PullRequestState.MERGED -> SubjectState.PullMerged
    state == PullRequestState.CLOSED -> SubjectState.PullClosed
    isQueued -> SubjectState.PullQueued
    isDraft -> SubjectState.PullDraft
    else -> SubjectState.PullOpen
}

/** A repository label. [color] has the form `d73a4a`. */
@Immutable
data class LabelUi(val id: String, val name: String, val color: String, val description: String? = null)

fun LabelFields.toUi() = LabelUi(id, name, color, description?.ifBlank { null })

/** [progress] is between 0 and 1. */
@Immutable
data class MilestoneUi(
    val id: String,
    val number: Int,
    val title: String,
    val isClosed: Boolean = false,
    val dueOn: Instant? = null,
    val progress: Float = 0f,
)

fun MilestoneFields.toUi() =
    MilestoneUi(id, number, title, state == MilestoneState.CLOSED, dueOn, (progressPercentage / 100).toFloat())

/** The type of an issue, such as Bug or Feature. Organizations define their own. */
@Immutable
data class IssueTypeUi(val id: String, val name: String, val color: IssueTypeColor, val description: String? = null)

fun IssueTypeFields.toUi() = IssueTypeUi(id, name, color, description?.ifBlank { null })

/** A commit in the timeline. [author] is null when GitHub knows no account for it, then use [authorName]. */
@Immutable
data class CommitUi(
    val oid: String,
    val url: String,
    val headline: String,
    val committedAt: Instant,
    val author: ActorUi?,
    val authorName: String?,
    val authorAvatarUrl: String?,
    val checks: CheckState? = null,
    val isVerified: Boolean = false,
) {
    val shortOid: String get() = oid.take(7)
}

fun CommitReference.toUi() = CommitUi(
    oid = oid,
    url = url,
    headline = messageHeadline,
    committedAt = committedDate,
    author = author?.user?.actorFields?.toUi(),
    authorName = author?.name,
    authorAvatarUrl = author?.smallAvatarUrl,
    checks = statusCheckRollup?.state?.toCheckState(),
    isVerified = signature?.isValid == true,
)

/** The combined result of all checks of a commit. */
fun StatusState.toCheckState(): CheckState? = when (this) {
    StatusState.SUCCESS -> CheckState.Success
    StatusState.FAILURE, StatusState.ERROR -> CheckState.Failure
    StatusState.PENDING, StatusState.EXPECTED -> CheckState.Pending
    else -> null
}
