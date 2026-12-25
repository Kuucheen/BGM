package io.github.kuucheen.bettergithub.feature.insights.pulse

import io.github.kuucheen.bettergithub.feature.insights.graphql.PulseCommitsQuery
import io.github.kuucheen.bettergithub.feature.insights.graphql.PulseQuery
import io.github.kuucheen.bettergithub.feature.insights.graphql.fragment.PulseList
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

private const val MAX_PAGES = 10

/** What happened in [repo] during one [period]. */
internal class PulseModel(private val repo: RepoId, period: PulsePeriod, private val github: GitHubClient) : ScreenModel() {
    private val since = period.start()
    val searches = PulseSearches(since)

    val pulse: Loader<Pulse> = loader {
        val query = PulseQuery(
            owner = repo.owner,
            name = repo.name,
            mergedPulls = searches.mergedPulls.within(repo),
            openedPulls = searches.openedPulls.within(repo),
            closedIssues = searches.closedIssues.within(repo),
            openedIssues = searches.openedIssues.within(repo),
            unresolved = searches.unresolved.within(repo),
        )
        github.cachedQuery(query).map { Cached(it.value.toPulse(since), it.isFresh) }
    }

    val commits: Loader<PulseCommits?> = freshLoader { loadCommits() }

    private suspend fun loadCommits(): PulseCommits? {
        val commits = mutableListOf<PulseCommit>()
        var branch = ""
        var cursor: String? = null
        repeat(MAX_PAGES) {
            val data = github.query(PulseCommitsQuery(repo.owner, repo.name, "$since", cursor))
            val ref = (data.repository ?: throw GitHubException.NotFound()).defaultBranchRef ?: return null
            val history = ref.target?.onCommit?.history ?: return null
            branch = ref.name
            commits += history.nodes.orEmpty().filterNotNull().map {
                val user = it.author?.user
                PulseCommit(user?.login, it.author?.name, user?.avatarUrl, it.additions, it.deletions, it.parents.totalCount > 1)
            }
            cursor = history.pageInfo.endCursor
            if (!history.pageInfo.hasNextPage) return summarize(branch, commits, isComplete = true)
        }
        return summarize(branch, commits, isComplete = false)
    }
}

private fun PulseQuery.Data.toPulse(since: Instant): Pulse = Pulse(
    mergedPulls = mergedPulls.pulseList.toSection(),
    openedPulls = openedPulls.pulseList.toSection(),
    closedIssues = closedIssues.pulseList.toSection(),
    openedIssues = openedIssues.pulseList.toSection(),
    unresolved = unresolved.pulseList.toSection(useUpdate = true),
    releases = repository?.releases?.nodes.orEmpty().filterNotNull().mapNotNull { release ->
        val published = release.publishedAt?.takeIf { !release.isDraft && it >= since } ?: return@mapNotNull null
        PulseRelease(
            release.name?.ifBlank { null } ?: release.tagName, release.tagName, release.isPrerelease, release.author?.login, published,
        )
    },
)

/** The time of an entry is when it got into its list. With [useUpdate] that is the last time something happened. */
private fun PulseList.toSection(useUpdate: Boolean = false): PulseSection = PulseSection(
    issueCount,
    nodes.orEmpty().mapNotNull { node ->
        node?.onIssue?.let {
            val state = when {
                it.state == IssueState.OPEN -> SubjectState.IssueOpen
                it.stateReason in setOf(IssueStateReason.NOT_PLANNED, IssueStateReason.DUPLICATE) -> SubjectState.IssueNotPlanned
                else -> SubjectState.IssueClosed
            }
            PulseEntry(it.number, false, it.title, state, it.author?.login, if (useUpdate) it.updatedAt else it.closedAt ?: it.createdAt)
        } ?: node?.onPullRequest?.let {
            val state = when {
                it.pullState == PullRequestState.MERGED -> SubjectState.PullMerged
                it.pullState == PullRequestState.CLOSED -> SubjectState.PullClosed
                it.isDraft -> SubjectState.PullDraft
                else -> SubjectState.PullOpen
            }
            PulseEntry(it.number, true, it.title, state, it.author?.login, if (useUpdate) it.updatedAt else it.mergedAt ?: it.createdAt)
        }
    },
)
