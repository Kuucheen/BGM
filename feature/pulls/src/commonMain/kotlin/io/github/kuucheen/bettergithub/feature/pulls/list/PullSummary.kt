package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.pullSubjectState
import io.github.kuucheen.bettergithub.core.conversation.toCheckState
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.LabelInfo
import io.github.kuucheen.bettergithub.feature.pulls.graphql.fragment.PullRow
import kotlin.time.Instant

/** A pull request in a list. */
@Immutable
data class PullSummary(
    val id: String,
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    val author: String,
    /** When it was opened, merged or closed, depending on [state]. */
    val changedAt: Instant,
    val checks: CheckState?,
    val reviewDecision: PullRequestReviewDecision?,
    val labels: List<LabelInfo>,
    val assigneeAvatars: List<String>,
    val comments: Int,
    val linkedIssues: Int,
    val milestone: String?,
    /** Set when it doesn't target the default branch. */
    val otherBase: String?,
    /** Position and size of the stack it belongs to. */
    val stack: Pair<Int, Int>?,
)

/** The author name github.com shows for accounts that no longer exist. */
const val GHOST = "ghost"

fun PullRow.toSummary() = PullSummary(
    id = id,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    state = pullSubjectState(state, isDraft, isInMergeQueue),
    author = author?.login ?: GHOST,
    changedAt = mergedAt ?: closedAt ?: createdAt,
    checks = statusCheckRollup?.state?.toCheckState(),
    reviewDecision = reviewDecision,
    labels = labels?.nodes.orEmpty().filterNotNull().map { LabelInfo(it.name, it.color) },
    assigneeAvatars = assignees.nodes.orEmpty().mapNotNull { it?.avatarUrl },
    comments = totalCommentsCount ?: 0,
    linkedIssues = closingIssuesReferences?.totalCount ?: 0,
    milestone = milestone?.title,
    otherBase = baseRefName.takeIf { it != repository.defaultBranchRef?.name },
    stack = stackEntry?.let { entry -> stack?.let { entry.position to it.size } },
)
