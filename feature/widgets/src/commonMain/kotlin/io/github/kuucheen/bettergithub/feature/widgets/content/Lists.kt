package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetIssuesQuery
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetPullsQuery

/** More fit on no screen. */
internal const val MAX_ROWS = 15

/** What stands in front of the details of a row. */
internal data class RowStatus(val text: String, val tone: WidgetTone)

/** Pull requests found by [search]. With [showState] they say whether they can be merged, or why not. */
internal suspend fun GitHubClient.pulls(search: String, showState: Boolean = false, showRepository: Boolean = true): WidgetContent {
    val result = query(WidgetPullsQuery(search)).search
    val rows = result.nodes.orEmpty().mapNotNull { it?.onPullRequest }.map { pull ->
        val status = if (showState) pull.status() else null
        WidgetRow(
            icon = if (pull.isDraft) WidgetIcon.PullRequestDraft else WidgetIcon.PullRequest,
            tone = if (pull.isDraft) WidgetTone.Muted else WidgetTone.Success,
            title = pull.title,
            detail = origin(pull.repository.nameWithOwner.takeIf { showRepository }, pull.number),
            url = pull.url,
            time = pull.updatedAt.epochSeconds,
            status = status?.text,
            statusTone = status?.tone ?: WidgetTone.Muted,
        )
    }
    return WidgetContent(0, count = formatCount(result.issueCount), rows = rows)
}

internal suspend fun GitHubClient.issues(search: String, showRepository: Boolean = true): WidgetContent {
    val result = query(WidgetIssuesQuery(search)).search
    val rows = result.nodes.orEmpty().mapNotNull { it?.onIssue }.map { issue ->
        WidgetRow(
            icon = WidgetIcon.IssueOpened,
            tone = WidgetTone.Success,
            title = issue.title,
            detail = origin(issue.repository.nameWithOwner.takeIf { showRepository }, issue.number),
            url = issue.url,
            time = issue.updatedAt.epochSeconds,
        )
    }
    return WidgetContent(0, count = formatCount(result.issueCount), rows = rows)
}

private fun origin(repository: String?, number: Int) = if (repository == null) "#$number" else "$repository #$number"

private fun WidgetPullsQuery.OnPullRequest.status() =
    pullStatus(isDraft, isInMergeQueue, reviewDecision, mergeable, mergeStateStatus, statusCheckRollup?.state)

/** The one thing to know about an open pull request, the most urgent first. */
internal fun pullStatus(
    isDraft: Boolean,
    isInMergeQueue: Boolean,
    review: PullRequestReviewDecision?,
    mergeable: MergeableState,
    mergeState: MergeStateStatus,
    checks: StatusState?,
): RowStatus? = when {
    isInMergeQueue -> RowStatus("In merge queue", WidgetTone.Attention)
    review == PullRequestReviewDecision.CHANGES_REQUESTED -> RowStatus("Changes requested", WidgetTone.Danger)
    checks == StatusState.FAILURE || checks == StatusState.ERROR -> RowStatus("Checks failing", WidgetTone.Danger)
    mergeable == MergeableState.CONFLICTING -> RowStatus("Merge conflicts", WidgetTone.Danger)
    checks == StatusState.PENDING || checks == StatusState.EXPECTED -> RowStatus("Checks running", WidgetTone.Attention)
    isDraft -> RowStatus("Draft", WidgetTone.Muted)
    mergeState == MergeStateStatus.CLEAN || mergeState == MergeStateStatus.HAS_HOOKS -> RowStatus("Ready to merge", WidgetTone.Success)
    review == PullRequestReviewDecision.APPROVED -> RowStatus("Approved", WidgetTone.Success)
    review == PullRequestReviewDecision.REVIEW_REQUIRED -> RowStatus("Review required", WidgetTone.Attention)
    else -> null
}
