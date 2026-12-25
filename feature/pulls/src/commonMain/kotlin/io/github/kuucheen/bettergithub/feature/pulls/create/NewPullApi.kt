package io.github.kuucheen.bettergithub.feature.pulls.create

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.code.DiffFileResponse
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.MetadataActions
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreatePullRequestInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.pulls.graphql.CreatePullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ExistingPullsQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.NewPullSetupQuery
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.Serializable

private val TRIAGE = setOf(
    RepositoryPermission.TRIAGE,
    RepositoryPermission.WRITE,
    RepositoryPermission.MAINTAIN,
    RepositoryPermission.ADMIN,
)

@Serializable
private class CompareResponse(
    val totalCommits: Int = 0,
    val commits: List<Commit> = emptyList(),
    val files: List<DiffFileResponse> = emptyList(),
) {
    @Serializable
    class Commit(val sha: String, val commit: Details, val author: Account? = null)

    @Serializable
    class Details(val message: String, val author: Signer? = null)

    @Serializable
    class Signer(val name: String? = null, val date: Instant? = null)

    @Serializable
    class Account(val login: String? = null, val avatarUrl: String? = null)
}

/** The requests behind the page for new pull requests. All functions throw `GitHubException`. */
class NewPullApi(private val github: GitHubClient) {
    private val metadata = MetadataActions(github)

    suspend fun loadBase(repo: RepoId): BaseRepo {
        val data = github.query(NewPullSetupQuery(repo.owner, repo.name))
        val repository = data.repository ?: throw GitHubException.NotFound()
        return BaseRepo(
            own = NetworkRepo(repository.id, repo, repository.defaultBranchRef?.name),
            parent = repository.parent?.let { NetworkRepo(it.id, RepoId(it.owner.login, it.name), it.defaultBranchRef?.name) },
            forks = repository.forks.nodes.orEmpty().filterNotNull()
                .map { NetworkRepo(it.id, RepoId(it.owner.login, it.name), it.defaultBranchRef?.name) },
            templates = repository.pullRequestTemplates.orEmpty().mapNotNull { template ->
                template.body?.takeIf { it.isNotBlank() }?.let { PullTemplate(template.filename.orEmpty().substringAfterLast('/'), it) }
            },
            viewerLogin = data.viewer.login,
            canTriage = repository.viewerPermission in TRIAGE,
        )
    }

    suspend fun compare(base: PullSide, head: PullSide): PullComparison = coroutineScope {
        val existing = async { findExisting(base, head) }
        val range = "${base.branch.encodeSegment()}...${head.nameIn(base.repo).encodeSegment()}"
        val response = github.get<CompareResponse>("/repos/${base.repo}/compare/$range", "per_page" to 100)
        PullComparison(
            response.totalCommits,
            response.commits.map { it.toCommit() },
            response.files.map { it.toDiffFile() },
            existing.await(),
        )
    }

    private fun CompareResponse.Commit.toCommit() =
        NewCommit(
            sha,
            CommitMessage.of(commit.message),
            author?.login ?: commit.author?.name.orEmpty(),
            author?.avatarUrl,
            commit.author?.date,
        )

    private suspend fun findExisting(base: PullSide, head: PullSide): LinkedSubject? =
        github.query(ExistingPullsQuery(base.repo.owner, base.repo.name, base.branch, head.branch)).repository?.pullRequests?.nodes
            .orEmpty()
            .firstOrNull { it?.headRepositoryOwner?.login == head.repo.owner }?.pullReference?.toUi()

    /** Creates the pull request and returns what identifies it. */
    suspend fun create(page: NewPullPage, draft: PullDraft): SubjectRef {
        val head = page.head ?: throw GitHubException.Validation("Choose a branch first.")
        val input = createInput(page, head, PullText(draft.title.trim(), draft.body), draft.isDraft, draft.maintainersCanPush)
        val created = github.mutate(CreatePullMutation(input)).createPullRequest?.pullRequest
            ?: throw GitHubException.Unexpected("GitHub didn't return the new pull request. Check the list before trying again.")
        return SubjectRef(created.id, page.base.own.repo, created.number, SubjectKind.PullRequest)
    }

    /** Labels, people and so on can only be set after the pull request exists. */
    suspend fun saveExtras(pull: SubjectRef, extras: PullExtras) {
        val changes = buildList<suspend () -> Unit> {
            add { metadata.changeReviewRequests(pull, emptyList(), extras.reviewers) }
            add { metadata.changeAssignees(pull.id, emptyList(), extras.assignees) }
            add { metadata.changeLabels(pull.id, emptyList(), extras.labels) }
            if (extras.milestone != null) add { metadata.setMilestone(pull, extras.milestone) }
            extras.projects.forEach { add { metadata.addToProject(it.id, pull.id) } }
        }
        // One that isn't possible, such as a missing permission for projects, must not prevent the others.
        val errors = changes.mapNotNull { change ->
            try {
                change()
                null
            } catch (e: GitHubException) {
                e
            }
        }
        errors.firstOrNull()?.let { throw it }
    }
}

internal fun createInput(
    page: NewPullPage,
    head: PullSide,
    text: PullText,
    isDraft: Boolean,
    maintainersCanPush: Boolean,
): CreatePullRequestInput {
    val base = page.base.own.repo
    val isFork = head.repo != base
    // The owner tells forks apart, except when the original belongs to the same one.
    val needsId = isFork && head.repo.owner == base.owner
    return CreatePullRequestInput(
        repositoryId = page.base.own.id,
        baseRefName = page.baseBranch,
        headRefName = if (isFork && !needsId) "${head.repo.owner}:${head.branch}" else head.branch,
        headRepositoryId = Optional.presentIfNotNull(page.base.network.firstOrNull { needsId && it.repo == head.repo }?.id),
        title = text.title,
        body = Optional.present(text.body),
        draft = Optional.present(isDraft),
        maintainerCanModify = if (isFork) Optional.present(maintainersCanPush) else Optional.absent(),
    )
}
