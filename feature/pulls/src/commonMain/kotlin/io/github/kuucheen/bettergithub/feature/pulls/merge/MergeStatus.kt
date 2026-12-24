package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision

/** Everything GitHub says about whether and how a pull request can be merged. */
@Immutable
data class MergeStatus(
    val pullId: String,
    val state: SubjectState,
    val headSha: String,
    val baseBranch: String,
    val head: HeadBranch,
    val mergeable: MergeableState,
    val mergeState: MergeStateStatus,
    val reviews: ReviewStatus,
    val unresolvedConversations: Int,
    val rules: BranchRules,
    val permissions: MergePermissions,
    /** The methods allowed for the base branch, the preferred one first. */
    val methods: List<PullRequestMergeMethod>,
    /** Commit titles and texts GitHub suggests. */
    val messages: Map<PullRequestMergeMethod, CommitText> = emptyMap(),
    val commitEmails: List<String> = emptyList(),
    val autoMerge: AutoMerge? = null,
    val queue: MergeQueue? = null,
    val isStacked: Boolean = false,
) {
    /** GitHub is still working something out, so the answer will be different in a moment. */
    val isUnsettled: Boolean get() = !state.isFinished && mergeable !in setOf(MergeableState.MERGEABLE, MergeableState.CONFLICTING)
}

/** Merged and closed pull requests. */
val SubjectState.isFinished: Boolean get() = this == SubjectState.PullMerged || this == SubjectState.PullClosed

@Immutable
data class HeadBranch(
    val name: String,
    /** Null when the fork was deleted. */
    val repo: RepoId?,
    val repoId: String?,
    /** Null when the branch was deleted. */
    val refId: String?,
    val canDelete: Boolean,
    val canPush: Boolean,
)

@Immutable
data class ReviewStatus(
    val decision: PullRequestReviewDecision?,
    /** People with write access who approve, or ask for changes. */
    val approvedBy: List<String> = emptyList(),
    val changesRequestedBy: List<String> = emptyList(),
    /** Names of the people and teams whose review is still missing. */
    val awaiting: List<String> = emptyList(),
    val awaitingCodeOwners: List<String> = emptyList(),
)

@Immutable
data class MergePermissions(
    val canMerge: Boolean,
    val canUpdate: Boolean,
    val canUpdateBranch: Boolean = false,
    val canBypass: Boolean = false,
    val canEnableAutoMerge: Boolean = false,
    val canDisableAutoMerge: Boolean = false,
    val canJumpQueue: Boolean = false,
    val canClose: Boolean = false,
    val canReopen: Boolean = false,
)

@Immutable
data class CommitText(val title: String, val body: String)

@Immutable
data class AutoMerge(val method: PullRequestMergeMethod, val enabledBy: String?)

/** The merge queue of the base branch, with the [position] of the pull request once it is in there. */
@Immutable
data class MergeQueue(val url: String, val method: PullRequestMergeMethod?, val position: Int? = null, val secondsToMerge: Int? = null)
