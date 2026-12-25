package io.github.kuucheen.bettergithub.feature.code.branches

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.feature.code.commit.pullState
import io.github.kuucheen.bettergithub.feature.code.graphql.BranchDetailsQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.BranchesQuery
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.history.toCheckState
import io.github.kuucheen.bettergithub.feature.code.history.toPerson
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@Immutable
data class Branch(
    val id: String,
    val name: String,
    val sha: String,
    val date: Instant?,
    val author: Person?,
    val mayBeDeleted: Boolean,
    /** Deleted a moment ago. The entry stays in the list so that this can be undone. */
    val isDeleted: Boolean = false,
)

@Immutable
data class BranchList(
    val repositoryId: String,
    val viewer: String,
    val defaultBranch: String?,
    val branches: List<Branch>,
    val total: Int,
    /** Where to continue. Null when all branches are known. */
    val next: String?,
)

/** What is loaded for branches on screen only. */
@Immutable
data class BranchDetails(
    val ahead: Int,
    val behind: Int,
    val isProtected: Boolean,
    val checks: CheckState?,
    val pull: PullOfBranch?,
)

@Immutable
data class PullOfBranch(val number: Int, val title: String, val state: SubjectState) {
    val isFinished: Boolean get() = state == SubjectState.PullMerged || state == SubjectState.PullClosed
}

enum class BranchTab(val title: String) { Active("Active"), Yours("Yours"), Stale("Stale"), All("All") }

/** GitHub calls branches stale that nobody has changed for three months. */
private val STALE_AFTER = 90.days

fun BranchList.of(tab: BranchTab, search: String, now: Instant): List<Branch> {
    val newest = compareByDescending<Branch> { it.name == defaultBranch }.thenByDescending { it.date ?: Instant.DISTANT_PAST }
    val isStale = { branch: Branch -> branch.date.let { it == null || now - it > STALE_AFTER } }
    return branches.filter { branch ->
        branch.name.contains(search.trim(), ignoreCase = true) && when (tab) {
            BranchTab.All -> true
            BranchTab.Yours -> branch.author?.login == viewer
            BranchTab.Active -> branch.name == defaultBranch || !isStale(branch)
            BranchTab.Stale -> branch.name != defaultBranch && isStale(branch)
        }
    }.sortedWith(newest)
}

fun BranchesQuery.Data.toBranchList(): BranchList {
    val repository = repository ?: throw GitHubException.NotFound()
    val refs = repository.refs
    return BranchList(
        repositoryId = repository.id,
        viewer = viewer.login,
        defaultBranch = repository.defaultBranchRef?.name,
        branches = refs?.nodes.orEmpty().mapNotNull { it?.toBranch() },
        total = refs?.totalCount ?: 0,
        next = refs?.pageInfo?.endCursor.takeIf { refs?.pageInfo?.hasNextPage == true },
    )
}

private fun BranchesQuery.Node.toBranch() = Branch(
    id = id,
    name = name,
    sha = target?.oid.orEmpty(),
    date = target?.onCommit?.committedDate,
    author = target?.onCommit?.author?.commitPerson?.toPerson(),
    mayBeDeleted = refUpdateRule?.allowsDeletions ?: true,
)

fun BranchDetailsQuery.OnRef.toDetails(): BranchDetails {
    val pull = associatedPullRequests.nodes?.firstOrNull()
    return BranchDetails(
        // The question was how far the default branch is ahead of this one, so the answers are the other way round.
        ahead = compare?.behindBy ?: 0,
        behind = compare?.aheadBy ?: 0,
        isProtected = (rules?.totalCount ?: 0) > 0,
        checks = target?.onCommit?.statusCheckRollup?.state?.toCheckState(),
        pull = pull?.let { PullOfBranch(it.number, it.title, pullState(it.state, it.isDraft, it.isInMergeQueue)) },
    )
}
