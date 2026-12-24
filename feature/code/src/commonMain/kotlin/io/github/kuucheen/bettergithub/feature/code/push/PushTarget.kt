package io.github.kuucheen.bettergithub.feature.code.push

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryRuleType
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitTargetQuery

/** The branch a commit is meant for, and what the user may do with it. */
@Immutable
data class PushTarget(
    val repositoryId: String,
    val viewer: String,
    /** Null in an empty repository. */
    val branch: String?,
    val head: String?,
    val canWrite: Boolean,
    /** Why GitHub probably refuses to change the branch directly. */
    val obstacle: String?,
    /** True if there is no way around the [obstacle], not even for administrators. */
    val isLocked: Boolean,
)

private val writers = setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)

fun CommitTargetQuery.Data.toPushTarget(wantedBranch: String?): PushTarget {
    val repository = repository ?: throw GitHubException.NotFound()
    if (repository.isArchived) throw GitHubException.Validation("This repository is archived, so nothing can be changed.")
    val branch = if (wantedBranch == null) repository.defaultBranchRef?.targetBranch else repository.ref?.targetBranch
    if (branch == null && !repository.isEmpty) {
        throw GitHubException.Validation("$wantedBranch is not a branch. Switch to a branch to make changes.")
    }
    val rules = branch?.rules?.nodes.orEmpty().mapNotNull { it?.type }
    val isLocked = branch?.refUpdateRule?.viewerCanPush == false || RepositoryRuleType.LOCK_BRANCH in rules
    val needsPull = RepositoryRuleType.PULL_REQUEST in rules || (branch?.refUpdateRule?.requiredApprovingReviewCount ?: 0) > 0
    return PushTarget(
        repositoryId = repository.id,
        viewer = viewer.login,
        branch = branch?.name,
        head = branch?.target?.oid,
        canWrite = repository.viewerPermission in writers,
        obstacle = when {
            isLocked -> "This branch is protected. You can't commit to it directly."
            needsPull -> "Changes to this branch are supposed to go through a pull request."
            else -> null
        },
        isLocked = isLocked,
    )
}

/** `octocat-patch-3` if the first two are taken, as on github.com. */
fun nextPatchBranch(login: String, existing: Collection<String>): String =
    generateSequence(1) { it + 1 }.map { "$login-patch-$it" }.first { it !in existing }
