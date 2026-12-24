package io.github.kuucheen.bettergithub.feature.home

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.feature.home.graphql.NeedsAttentionQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.fragment.AttentionPull
import kotlin.time.Instant

/** Why something is waiting for the user, most urgent first. */
enum class AttentionReason(val title: String) {
    ReviewRequested("Review requested"),
    ChangesRequested("Changes requested"),
    ChecksFailing("Checks failing"),
    Conflicts("Merge conflicts"),
    ReadyToMerge("Ready to merge"),
    Assigned("Assigned to you"),
}

data class AttentionItem(
    val reason: AttentionReason,
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    val updatedAt: Instant,
    /** The author, unless it is the user. */
    val author: String? = null,
) {
    val route: Route get() = if (reason == AttentionReason.Assigned) Route.Issue(repo, number) else Route.Pull(repo, number)
}

fun NeedsAttentionQuery.Data.toAttentionItems(): List<AttentionItem> {
    val reviews = reviewRequests.nodes.orEmpty().mapNotNull { it?.attentionPull }
        .map { it.toItem(AttentionReason.ReviewRequested).copy(author = it.author?.login) }
    val pulls = pulls.nodes.orEmpty().mapNotNull { it?.attentionPull }.mapNotNull { pull -> pull.reason()?.let { pull.toItem(it) } }
    val issues = issues.nodes.orEmpty().mapNotNull { it?.onIssue }.map {
        AttentionItem(
            reason = AttentionReason.Assigned,
            repo = RepoId(it.repository.owner.login, it.repository.name),
            number = it.number,
            title = it.title,
            state = SubjectState.IssueOpen,
            updatedAt = it.updatedAt,
        )
    }
    return (reviews + pulls + issues).sortedWith(compareBy<AttentionItem> { it.reason }.thenByDescending { it.updatedAt })
}

private fun AttentionPull.toItem(reason: AttentionReason) = AttentionItem(
    reason = reason,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    state = if (isDraft) SubjectState.PullDraft else SubjectState.PullOpen,
    updatedAt = updatedAt,
)

private fun AttentionPull.reason() = attentionReason(isDraft, isInMergeQueue, reviewDecision, mergeable, mergeStateStatus, statusCheckRollup?.state)

/** What the author of an open pull request should do next, or null when it is others' turn. */
internal fun attentionReason(
    isDraft: Boolean,
    isInMergeQueue: Boolean,
    review: PullRequestReviewDecision?,
    mergeable: MergeableState,
    mergeState: MergeStateStatus,
    checks: StatusState?,
): AttentionReason? = when {
    isInMergeQueue -> null
    review == PullRequestReviewDecision.CHANGES_REQUESTED -> AttentionReason.ChangesRequested
    checks == StatusState.FAILURE || checks == StatusState.ERROR -> AttentionReason.ChecksFailing
    mergeable == MergeableState.CONFLICTING -> AttentionReason.Conflicts
    !isDraft && mergeState in setOf(MergeStateStatus.CLEAN, MergeStateStatus.HAS_HOOKS) -> AttentionReason.ReadyToMerge
    else -> null
}
