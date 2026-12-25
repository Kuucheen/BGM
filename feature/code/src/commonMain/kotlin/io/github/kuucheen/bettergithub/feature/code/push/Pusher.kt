package io.github.kuucheen.bettergithub.feature.code.push

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommitMessage as GraphQlCommitMessage
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommittableBranch
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateCommitOnBranchInput
import io.github.kuucheen.bettergithub.feature.code.graphql.BranchFileQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitChangesMutation
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitOidQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitTargetQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.DeleteBranchMutation
import io.github.kuucheen.bettergithub.feature.code.graphql.PatchBranchesQuery
import io.github.kuucheen.bettergithub.feature.code.shared.createBranch
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val FORK_ATTEMPTS = 20
private val FORK_PAUSE = 2.seconds

class CommitMessage(val headline: String, val body: String)

/** Where a commit ended up. */
sealed interface PushResult {
    /** On the branch that was open. Null stands for the first branch of a repository that was empty. */
    data class Direct(val branch: String?) : PushResult

    /** On a new branch. [head] names it the way pull requests do, so forks are included. */
    data class NewBranch(val base: String, val head: String) : PushResult
}

/** Makes commits, on the branch itself, on a new one, or in a fork for people without write access. */
class Pusher(private val github: GitHubClient) {
    suspend fun findTarget(repo: RepoId, branch: String?): PushTarget =
        github.query(CommitTargetQuery(repo.owner, repo.name, "refs/heads/${branch.orEmpty()}")).toPushTarget(branch)

    suspend fun suggestBranch(repo: RepoId, target: PushTarget): String {
        // Forks may already have more of them, but asking them all isn't worth it: GitHub reports names that are taken.
        val refs = github.query(PatchBranchesQuery(repo.owner, repo.name, "${target.viewer}-patch-")).repository?.refs
        return nextPatchBranch(target.viewer, refs?.nodes.orEmpty().mapNotNull { it?.name })
    }

    /**
     * Commits [edits] to the branch of [target], or to [newBranch] if there is one. That one starts at [base], the commit
     * the edits were made on, so that a pull request shows conflicts instead of undoing what others did since.
     */
    suspend fun push(
        repo: RepoId,
        target: PushTarget,
        edits: List<FileEdit>,
        message: CommitMessage,
        newBranch: String?,
        base: String? = null,
    ): PushResult {
        val branch = target.branch ?: return startRepository(repo, edits, message)
        val head = base ?: target.head ?: throw GitHubException.NotFound("The branch $branch is gone.")
        if (newBranch == null) {
            commit(repo, branch, unchangedHead(repo, branch, edits), edits, message)
            return PushResult.Direct(branch)
        }
        val destination = if (target.canWrite) repo else fork(repo, target.viewer)
        val id = if (target.canWrite) github.createBranch(
            target.repositoryId,
            newBranch,
            head,
        ) else branchInFork(destination, newBranch, branch, head)
        try {
            commit(destination, newBranch, head, edits, message)
        } catch (e: GitHubException) {
            deleteBranch(id)
            throw e
        }
        return PushResult.NewBranch(branch, if (destination == repo) newBranch else "${destination.owner}:$newBranch")
    }

    private suspend fun commit(repo: RepoId, branch: String, head: String, edits: List<FileEdit>, message: CommitMessage) {
        val input = CreateCommitOnBranchInput(
            branch = CommittableBranch(repositoryNameWithOwner = Optional.present("$repo"), branchName = Optional.present(branch)),
            expectedHeadOid = head,
            fileChanges = Optional.present(edits.toFileChanges()),
            message = GraphQlCommitMessage(headline = message.headline, body = Optional.present(message.body.ifBlank { null })),
        )
        github.mutate(CommitChangesMutation(input))
    }

    /** The current commit of the [branch], unless somebody changed one of the same files since they were opened. */
    private suspend fun unchangedHead(repo: RepoId, branch: String, edits: List<FileEdit>): String {
        var head: String? = null
        for ((path, expected) in edits.flatMap { it.expectedFiles() }) {
            // All files are looked up in the same commit. GitHub refuses the change if there is a newer one by then.
            val commit = head ?: "refs/heads/$branch"
            val current = github.query(BranchFileQuery(repo.owner, repo.name, commit, "$commit:$path")).repository
            val blob = current?.file?.oid
            when {
                expected != null && blob != expected ->
                    throw GitHubException.Conflict(
                        "Somebody else changed $path in the meantime. Commit to a new branch to keep both versions.",
                    )
                expected == null && blob != null ->
                    throw GitHubException.Conflict("There already is a file named $path. Commit to a new branch to replace it.")
            }
            head = current?.head?.oid ?: break
        }
        return head ?: throw GitHubException.NotFound("The branch $branch is gone.")
    }

    /** The GraphQL mutation needs a branch, which empty repositories don't have. */
    private suspend fun startRepository(repo: RepoId, edits: List<FileEdit>, message: CommitMessage): PushResult {
        val text = if (message.body.isBlank()) message.headline else "${message.headline}\n\n${message.body}"
        for (edit in edits) {
            val content = edit.content ?: continue
            val body = buildJsonObject {
                put("message", text)
                put("content", Base64.encode(content))
            }
            github.put<Unit>("repos/$repo/contents/${edit.path.encodePath()}", body)
        }
        return PushResult.Direct(null)
    }

    /** Returns the user's fork. GitHub answers with the existing one if there is one, and creates new ones in the background. */
    private suspend fun fork(repo: RepoId, viewer: String): RepoId {
        val name = github.post<ForkResponse>("repos/$repo/forks", buildJsonObject { put("default_branch_only", false) }).fullName
        val fork = RepoId.parse(name) ?: RepoId(viewer, repo.name)
        repeat(FORK_ATTEMPTS) {
            if (github.check("repos/$fork/commits/HEAD")) return fork
            delay(FORK_PAUSE)
        }
        throw GitHubException.Unexpected("GitHub is still creating your fork. Try again in a minute.")
    }

    private suspend fun branchInFork(fork: RepoId, name: String, base: String, head: String): String {
        val known = github.query(CommitOidQuery(fork.owner, fork.name, head)).repository ?: throw GitHubException.NotFound()
        val id = known.id
        return try {
            github.createBranch(id, name, head)
        } catch (e: GitHubException.Network) {
            throw e
        } catch (e: GitHubException) {
            // An older fork may not know the newest commits yet. Anything else can't be helped by changing its branches.
            if (known.`object` != null || "already exists" in e.message) throw e
            github.post<Unit>("repos/$fork/merge-upstream", buildJsonObject { put("branch", base) })
            github.createBranch(id, name, head)
        }
    }

    private suspend fun deleteBranch(id: String) {
        try {
            github.mutate(DeleteBranchMutation(id))
        } catch (_: GitHubException) {
            // The error that led here matters more to the user than a leftover branch.
        }
    }
}

@Serializable
private data class ForkResponse(val fullName: String)
