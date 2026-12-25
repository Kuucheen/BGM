package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Instant

/** A repository of the same network: the original or one of its forks. */
@Immutable
data class NetworkRepo(val id: String, val repo: RepoId, val defaultBranch: String?)

@Immutable
data class PullTemplate(val name: String, val body: String)

/** What the repository that receives the pull request offers for it. */
@Immutable
data class BaseRepo(
    val own: NetworkRepo,
    /** Null when it isn't a fork. */
    val parent: NetworkRepo?,
    /** The forks the user can push to. */
    val forks: List<NetworkRepo>,
    val templates: List<PullTemplate>,
    val viewerLogin: String,
    /** Whether the user may set labels, reviewers and so on. */
    val canTriage: Boolean,
) {
    val network: List<NetworkRepo> get() = listOfNotNull(own, parent) + forks

    /** GitHub uses the one without a special name when there are several. */
    val defaultTemplate: PullTemplate?
        get() = templates.firstOrNull { it.name.substringBefore('.').equals("pull_request_template", ignoreCase = true) } ?: templates
            .singleOrNull()
}

@Immutable
data class NewCommit(val sha: String, val message: CommitMessage, val author: String, val avatarUrl: String?, val date: Instant?)

/** The changes between both branches. */
@Immutable
data class PullComparison(
    val commitCount: Int,
    /** The first 100. */
    val commits: List<NewCommit>,
    val files: List<DiffFile>,
    /** An open pull request for the same branches. */
    val existing: LinkedSubject?,
)

@Immutable
data class NewPullPage(
    val base: BaseRepo,
    val baseBranch: String,
    /** Null until the user has chosen a branch. */
    val head: PullSide?,
    /** Null while it is loading, and when there is nothing to compare. */
    val comparison: PullComparison? = null,
    /** Why the branches can't be compared. */
    val problem: String? = null,
) {
    val baseSide: PullSide get() = PullSide(base.own.repo, baseBranch)
    val canCreate: Boolean get() = comparison != null && comparison.commitCount > 0 && comparison.existing == null
}
