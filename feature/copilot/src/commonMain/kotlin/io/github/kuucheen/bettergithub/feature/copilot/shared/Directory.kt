package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.feature.copilot.graphql.PullOfBranchQuery
import io.github.kuucheen.bettergithub.feature.copilot.graphql.PullsByIdQuery
import io.github.kuucheen.bettergithub.feature.copilot.graphql.SubjectTitleQuery
import io.github.kuucheen.bettergithub.feature.copilot.graphql.fragment.PullFields
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/** The shape in which GitHub's newer APIs mention people and repositories. */
@Serializable
internal data class IdReference(val id: Long? = null)

@Immutable
@Serializable
internal data class Person(val id: Long, val login: String, val avatarUrl: String)

@Serializable
private data class RepositoryResponse(val fullName: String)

@Immutable
internal data class PullInfo(
    val nodeId: String,
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    val additions: Int,
    val deletions: Int,
    val base: String,
    val head: String,
)

@Immutable
internal data class SubjectInfo(val title: String, val state: SubjectState)

/**
 * Finds out who and what is behind the bare ids in answers of the agent and Spaces APIs.
 *
 * Names only make a screen nicer, so a failed lookup leaves the entry out instead of failing. Each view model has its own
 * directory, which asks for everything only once.
 */
internal class Directory(private val github: GitHubClient) {
    private val repositories = mutableMapOf<Long, RepoId>()
    private val people = mutableMapOf<Long, Person>()

    suspend fun repositories(ids: Set<Long>): Map<Long, RepoId> = repositories.lookUp(ids) {
        // Not in the REST description, but it is the address GitHub itself puts into links to further pages.
        RepoId.parse(github.get<RepositoryResponse>("/repositories/$it").fullName)
    }

    suspend fun people(ids: Set<Long>): Map<Long, Person> = people.lookUp(ids) { github.get<Person>("/user/$it") }

    suspend fun pulls(nodeIds: Set<String>): Map<String, PullInfo> {
        if (nodeIds.isEmpty()) return emptyMap()
        val nodes = orNull { github.query(PullsByIdQuery(nodeIds.toList())).nodes }.orEmpty()
        return nodes.mapNotNull { it?.pullFields?.toInfo() }.associateBy { it.nodeId }
    }

    /** The newest pull request from [branch], for tasks that name a branch but no pull request. */
    suspend fun pullOf(repo: RepoId, branch: String): PullInfo? = orNull {
        github.query(PullOfBranchQuery(repo.owner, repo.name, branch)).repository?.pullRequests?.nodes?.firstOrNull()?.pullFields?.toInfo()
    }

    suspend fun subject(repo: RepoId, number: Int): SubjectInfo? = orNull {
        val subject = github.query(SubjectTitleQuery(repo.owner, repo.name, number)).repository?.issueOrPullRequest
        val issue = subject?.onIssue
        val pull = subject?.onPullRequest
        when {
            issue != null -> SubjectInfo(issue.title, issueState(issue.issueState, issue.stateReason))
            pull != null -> SubjectInfo(pull.title, pullState(pull.pullState, pull.isDraft))
            else -> null
        }
    }

    private suspend fun <T : Any> MutableMap<Long, T>.lookUp(ids: Set<Long>, load: suspend (Long) -> T?): Map<Long, T> {
        val missing = ids - keys
        val found = coroutineScope { missing.map { id -> async { id to orNull { load(id) } } }.awaitAll() }
        found.forEach { (id, value) -> if (value != null) put(id, value) }
        return filterKeys { it in ids }
    }

    private suspend fun <T> orNull(load: suspend () -> T): T? = try {
        load()
    } catch (_: GitHubException) {
        null
    }
}

private fun PullFields.toInfo() = PullInfo(
    nodeId = id,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    state = pullState(state, isDraft),
    additions = additions,
    deletions = deletions,
    base = baseRefName,
    head = headRefName,
)

private fun pullState(state: PullRequestState, isDraft: Boolean) = when (state) {
    PullRequestState.MERGED -> SubjectState.PullMerged
    PullRequestState.CLOSED -> SubjectState.PullClosed
    else -> if (isDraft) SubjectState.PullDraft else SubjectState.PullOpen
}

private fun issueState(state: IssueState, reason: IssueStateReason?) = when {
    state != IssueState.CLOSED -> SubjectState.IssueOpen
    reason == IssueStateReason.NOT_PLANNED || reason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
    else -> SubjectState.IssueClosed
}
