package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.feature.issues.graphql.SearchIssuesQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.ListIssue
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.ListPull
import kotlin.time.Instant

/** An issue or pull request in a list, with everything its row shows and the quick actions change. */
@Immutable
data class IssueItem(
    val subject: LinkedSubject,
    val author: String,
    val createdAt: Instant,
    val closedAt: Instant?,
    val labels: List<LabelUi>,
    val assignees: List<ActorUi>,
    val commentCount: Int,
    val milestone: MilestoneUi? = null,
    val type: IssueTypeUi? = null,
    val linkedPulls: Int = 0,
    val subIssues: SubIssueProgress = SubIssueProgress(0, 0),
    val permissions: IssuePermissions = IssuePermissions(),
) {
    val id: String get() = subject.id
    val isOpen: Boolean get() = subject.state == SubjectState.IssueOpen

    /** `octocat opened 3 days ago`, the way github.com describes issues in lists. */
    val subtitle: String
        get() = if (closedAt == null) "$author opened ${createdAt.relativeTime()}" else "by $author was closed ${closedAt.relativeTime()}"
}

/** How many of the issues below another one are done. */
@Immutable
data class SubIssueProgress(val completed: Int, val total: Int)

@Immutable
data class IssuePermissions(
    val canClose: Boolean = false,
    val canReopen: Boolean = false,
    val canLabel: Boolean = false,
    val canAssign: Boolean = false,
    val canSetMilestone: Boolean = false,
)

/** One page of a search in GitHub's syntax. */
internal suspend fun GitHubClient.searchIssues(search: String, cursor: String?): Page<IssueItem> {
    val result = query(SearchIssuesQuery(search, cursor)).search
    return Page(
        items = result.nodes.orEmpty().mapNotNull { it?.listIssue?.toItem() ?: it?.listPull?.toItem() },
        nextCursor = result.pageInfo.endCursor.takeIf { result.pageInfo.hasNextPage },
        totalCount = result.issueCount,
    )
}

internal fun ListIssue.toItem() = IssueItem(
    subject = issueReference.toUi(),
    author = author?.actorFields?.login ?: ActorUi.Ghost.login,
    createdAt = createdAt,
    closedAt = closedAt,
    labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
    assignees = assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
    commentCount = comments.totalCount,
    milestone = milestone?.milestoneFields?.toUi(),
    type = issueType?.issueTypeFields?.toUi(),
    linkedPulls = closedByPullRequestsReferences?.totalCount ?: 0,
    subIssues = SubIssueProgress(subIssuesSummary.completed, subIssuesSummary.total),
    permissions = IssuePermissions(viewerCanClose, viewerCanReopen, viewerCanLabel, viewerCanAssign, viewerCanSetMilestone),
)

private fun ListPull.toItem() = IssueItem(
    subject = pullReference.toUi(),
    author = author?.actorFields?.login ?: ActorUi.Ghost.login,
    createdAt = createdAt,
    closedAt = closedAt,
    labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
    assignees = assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
    commentCount = comments.totalCount,
)
