package io.github.kuucheen.bettergithub.feature.reposettings.branches

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateBranchProtectionRuleInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.RequiredStatusCheckInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateBranchProtectionRuleInput
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.fragment.BypassActors
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.fragment.ProtectionRuleFields
import io.github.kuucheen.bettergithub.feature.reposettings.toActor

/** A check that has to succeed. Without an [app], anybody may report it. */
data class StatusCheck(val context: String, val app: Actor? = null)

enum class ForcePushers(val title: String) {
    Nobody("Nobody"),
    Specific("Specify who can force push"),
    Everyone("Everyone with push access"),
}

/** A branch protection rule with all of its options, those of a new one by default. */
data class ProtectionRule(
    val pattern: String = "",
    val requiresPullRequest: Boolean = false,
    val approvals: Int = 1,
    val dismissesStaleReviews: Boolean = false,
    val requiresCodeOwners: Boolean = false,
    val requiresLastPushApproval: Boolean = false,
    val restrictsDismissals: Boolean = false,
    val dismissers: List<Actor> = emptyList(),
    val pullRequestBypassers: List<Actor> = emptyList(),
    val requiresChecks: Boolean = false,
    val requiresUpToDate: Boolean = true,
    val checks: List<StatusCheck> = emptyList(),
    val requiresResolution: Boolean = false,
    val requiresSignatures: Boolean = false,
    val requiresLinearHistory: Boolean = false,
    val requiresDeployments: Boolean = false,
    val environments: List<String> = emptyList(),
    val isLocked: Boolean = false,
    val allowsForkSyncing: Boolean = false,
    val includesAdmins: Boolean = false,
    val restrictsPushes: Boolean = false,
    val blocksCreations: Boolean = true,
    val pushers: List<Actor> = emptyList(),
    val forcePushers: ForcePushers = ForcePushers.Nobody,
    val namedForcePushers: List<Actor> = emptyList(),
    val allowsDeletions: Boolean = false,
    /** False if the rule names somebody the user can't see, who would be removed by saving it. */
    val isComplete: Boolean = true,
) {
    /** Why the rule can't be saved. */
    val problem: String?
        get() = when {
            !isComplete -> "This rule names people, teams or apps that aren't visible here. Change it on github.com to keep them."
            pattern.isBlank() -> "Enter a branch name pattern."
            requiresChecks && checks.isEmpty() -> "Add a status check, or don't require any."
            requiresDeployments && environments.isEmpty() -> "Choose the environments that must be deployed to."
            else -> null
        }

    // The options below a switch only count while it is on. Everything else is always sent, so that nothing depends on
    // what GitHub does with missing fields.
    fun toUpdateInput(id: String) = UpdateBranchProtectionRuleInput(
        branchProtectionRuleId = id,
        pattern = Optional.present(pattern.trim()),
        requiresApprovingReviews = Optional.present(requiresPullRequest),
        requiredApprovingReviewCount = presentIf(requiresPullRequest, approvals),
        dismissesStaleReviews = presentIf(requiresPullRequest, dismissesStaleReviews),
        requiresCodeOwnerReviews = presentIf(requiresPullRequest, requiresCodeOwners),
        requireLastPushApproval = presentIf(requiresPullRequest, requiresLastPushApproval),
        restrictsReviewDismissals = presentIf(requiresPullRequest, restrictsDismissals),
        reviewDismissalActorIds = presentIf(requiresPullRequest && restrictsDismissals, dismissers.ids()),
        bypassPullRequestActorIds = presentIf(requiresPullRequest, pullRequestBypassers.ids()),
        requiresStatusChecks = Optional.present(requiresChecks),
        requiresStrictStatusChecks = presentIf(requiresChecks, requiresUpToDate),
        requiredStatusChecks = presentIf(requiresChecks, checks.toInput()),
        requiresConversationResolution = Optional.present(requiresResolution),
        requiresCommitSignatures = Optional.present(requiresSignatures),
        requiresLinearHistory = Optional.present(requiresLinearHistory),
        requiresDeployments = Optional.present(requiresDeployments),
        requiredDeploymentEnvironments = presentIf(requiresDeployments, environments),
        lockBranch = Optional.present(isLocked),
        lockAllowsFetchAndMerge = presentIf(isLocked, allowsForkSyncing),
        isAdminEnforced = Optional.present(includesAdmins),
        restrictsPushes = Optional.present(restrictsPushes),
        blocksCreations = presentIf(restrictsPushes, blocksCreations),
        pushActorIds = presentIf(restrictsPushes, pushers.ids()),
        allowsForcePushes = Optional.present(forcePushers == ForcePushers.Everyone),
        bypassForcePushActorIds = Optional.present(if (forcePushers == ForcePushers.Specific) namedForcePushers.ids() else emptyList()),
        allowsDeletions = Optional.present(allowsDeletions),
    )

    fun toCreateInput(repositoryId: String) = with(toUpdateInput("")) {
        CreateBranchProtectionRuleInput(
            repositoryId = repositoryId,
            pattern = this@ProtectionRule.pattern.trim(),
            requiresApprovingReviews = requiresApprovingReviews,
            requiredApprovingReviewCount = requiredApprovingReviewCount,
            dismissesStaleReviews = dismissesStaleReviews,
            requiresCodeOwnerReviews = requiresCodeOwnerReviews,
            requireLastPushApproval = requireLastPushApproval,
            restrictsReviewDismissals = restrictsReviewDismissals,
            reviewDismissalActorIds = reviewDismissalActorIds,
            bypassPullRequestActorIds = bypassPullRequestActorIds,
            requiresStatusChecks = requiresStatusChecks,
            requiresStrictStatusChecks = requiresStrictStatusChecks,
            requiredStatusChecks = requiredStatusChecks,
            requiresConversationResolution = requiresConversationResolution,
            requiresCommitSignatures = requiresCommitSignatures,
            requiresLinearHistory = requiresLinearHistory,
            requiresDeployments = requiresDeployments,
            requiredDeploymentEnvironments = requiredDeploymentEnvironments,
            lockBranch = lockBranch,
            lockAllowsFetchAndMerge = lockAllowsFetchAndMerge,
            isAdminEnforced = isAdminEnforced,
            restrictsPushes = restrictsPushes,
            blocksCreations = blocksCreations,
            pushActorIds = pushActorIds,
            allowsForcePushes = allowsForcePushes,
            bypassForcePushActorIds = bypassForcePushActorIds,
            allowsDeletions = allowsDeletions,
        )
    }
}

private fun <T> presentIf(on: Boolean, value: T): Optional<T> = if (on) Optional.present(value) else Optional.absent()

private fun List<Actor>.ids() = map { it.nodeId }

/** Without "any", GitHub would tie a check to whichever app reported it last. */
private fun List<StatusCheck>.toInput() = map {
    RequiredStatusCheckInput(
        context = it.context, appId = Optional.present(it.app?.nodeId ?: "any"),
    )
}

internal fun BypassActors.toActor(): Actor? = personActor?.toActor() ?: teamActor?.toActor() ?: appActor?.toActor()

internal fun ProtectionRuleFields.toRule(): ProtectionRule {
    val forcePushActors = bypassForcePushAllowances.nodes.orEmpty().mapNotNull { it?.actor?.bypassActors?.toActor() }
    val bypassers = bypassPullRequestAllowances.nodes.orEmpty().mapNotNull { it?.actor?.bypassActors?.toActor() }
    val dismissers = reviewDismissalAllowances.nodes.orEmpty().mapNotNull { allowance ->
        allowance?.actor?.let { it.personActor?.toActor() ?: it.teamActor?.toActor() ?: it.appActor?.toActor() }
    }
    val pushers = pushAllowances.nodes.orEmpty().mapNotNull { allowance ->
        allowance?.actor?.let { it.personActor?.toActor() ?: it.teamActor?.toActor() ?: it.appActor?.toActor() }
    }
    return ProtectionRule(
        pattern = pattern,
        requiresPullRequest = requiresApprovingReviews,
        approvals = requiredApprovingReviewCount ?: 0,
        dismissesStaleReviews = dismissesStaleReviews,
        requiresCodeOwners = requiresCodeOwnerReviews,
        requiresLastPushApproval = requireLastPushApproval,
        restrictsDismissals = restrictsReviewDismissals,
        dismissers = dismissers,
        pullRequestBypassers = bypassers,
        requiresChecks = requiresStatusChecks,
        requiresUpToDate = requiresStrictStatusChecks,
        checks = requiredStatusChecks.orEmpty().map { StatusCheck(it.context, it.app?.appActor?.toActor()) },
        requiresResolution = requiresConversationResolution,
        requiresSignatures = requiresCommitSignatures,
        requiresLinearHistory = requiresLinearHistory,
        requiresDeployments = requiresDeployments,
        environments = requiredDeploymentEnvironments.orEmpty().filterNotNull(),
        isLocked = lockBranch,
        allowsForkSyncing = lockAllowsFetchAndMerge,
        includesAdmins = isAdminEnforced,
        restrictsPushes = restrictsPushes,
        blocksCreations = blocksCreations,
        pushers = pushers,
        forcePushers = when {
            allowsForcePushes -> ForcePushers.Everyone
            forcePushActors.isNotEmpty() -> ForcePushers.Specific
            else -> ForcePushers.Nobody
        },
        namedForcePushers = forcePushActors,
        allowsDeletions = allowsDeletions,
        isComplete = forcePushActors.size + bypassers.size + dismissers.size + pushers.size == bypassForcePushAllowances.totalCount +
            bypassPullRequestAllowances.totalCount + reviewDismissalAllowances.totalCount + pushAllowances.totalCount,
    )
}
