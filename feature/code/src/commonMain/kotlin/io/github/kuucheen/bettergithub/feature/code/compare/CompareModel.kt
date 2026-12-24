package io.github.kuucheen.bettergithub.feature.code.compare

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.graphql.OpenPullBetweenQuery
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.toSummary
import io.github.kuucheen.bettergithub.feature.code.shared.encodeSegment
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The most files GitHub lists for a comparison. */
const val MOST_COMPARED_FILES = 300

@Immutable
data class ExistingPull(val number: Int, val title: String)

@Immutable
data class Comparison(
    val base: CompareSide,
    val head: CompareSide,
    val ahead: Int,
    val behind: Int,
    val commitCount: Int,
    val files: List<DiffFile>,
    /** The open pull request between the two branches, if there is one. */
    val pull: ExistingPull?,
)

class CompareModel(
    val repo: RepoId,
    private val base: String?,
    private val head: String?,
    private val github: GitHubClient,
) : ScreenModel() {
    val comparison: Loader<Comparison> = freshLoader { compare() }

    val commits: Pager<CommitSummary> = pager(CommitSummary::sha) { cursor ->
        val page = github.getPage<CommitResponse>(path(findSides()), cursor, itemsKey = "commits", perPage = 100)
        Page(page.items.map { it.toSummary() }, page.nextCursor)
    }

    /** The repository itself, the ones it was forked from, and its forks. */
    val network: Pager<RepoId> = pager({ it }) { cursor ->
        val related = if (cursor == null) {
            github.get<RepositoryResponse>("repos/$repo").let { listOfNotNull(it, it.parent, it.source) }
        } else {
            emptyList()
        }
        val forks = github.getPage<RepositoryResponse>("repos/$repo/forks", cursor, "sort" to "stargazers", perPage = 100)
        Page((related + forks.items).mapNotNull { RepoId.parse(it.fullName) }, forks.nextCursor)
    }

    private val _sides = MutableStateFlow(
        if (base != null && head != null) CompareSide.parse(base, repo) to CompareSide.parse(head, repo) else null,
    )

    /** Base and head. Null until it is known which branch takes the place of an end nobody has chosen. */
    val sides: StateFlow<Pair<CompareSide, CompareSide>?> = _sides.asStateFlow()

    private suspend fun findSides(): Pair<CompareSide, CompareSide> = _sides.value ?: run {
        val default = github.get<RepositoryResponse>("repos/$repo").defaultBranch
            ?: throw GitHubException.NotFound("This repository is empty.")
        (CompareSide.parse(base ?: default, repo) to CompareSide.parse(head ?: default, repo)).also { _sides.value = it }
    }

    /** What to choose in a fork: the same branch may not exist there. */
    fun findDefaultBranch(fork: RepoId, onFound: (String) -> Unit) = action("fork") {
        github.get<RepositoryResponse>("repos/$fork").defaultBranch?.let(onFound)
    }

    private fun path(sides: Pair<CompareSide, CompareSide>): String {
        val (base, head) = sides
        return "repos/$repo/compare/${base.nameIn(repo).encodeSegment()}...${head.nameIn(repo).encodeSegment()}"
    }

    private suspend fun compare(): Comparison = coroutineScope {
        val sides = findSides()
        val (base, head) = sides
        val pull = async { if (base == head) null else findPull(base, head) }
        // One commit is enough, because they are loaded separately. Files come with the first page only.
        val response = github.get<CompareResponse>(path(sides), "per_page" to 1)
        Comparison(
            base,
            head,
            response.aheadBy,
            response.behindBy,
            response.totalCommits,
            response.files.map { it.toDiffFile() },
            pull.await(),
        )
    }

    private suspend fun findPull(base: CompareSide, head: CompareSide): ExistingPull? {
        val pulls = github.query(OpenPullBetweenQuery(base.repo.owner, base.repo.name, base.ref, head.ref)).repository?.pullRequests?.nodes
        return pulls.orEmpty().firstOrNull { it?.headRepositoryOwner?.login == head.repo.owner }?.let { ExistingPull(it.number, it.title) }
    }
}
