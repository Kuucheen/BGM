package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.ktor.http.parameters
import kotlinx.serialization.Serializable

/** What a branch demands of pull requests, combined from its protection rule and all rulesets. */
@Immutable
data class BranchRules(
    val approvals: Int = 0,
    val codeOwners: Boolean = false,
    val lastPushApproval: Boolean = false,
    val resolvedConversations: Boolean = false,
    val checks: Set<String> = emptySet(),
    val upToDate: Boolean = false,
    val signedCommits: Boolean = false,
    val linearHistory: Boolean = false,
    val deployments: Set<String> = emptySet(),
    /** Null when every method the repository allows is fine. */
    val mergeMethods: Set<PullRequestMergeMethod>? = null,
) {
    operator fun plus(other: BranchRules) = BranchRules(
        approvals = maxOf(approvals, other.approvals),
        codeOwners = codeOwners || other.codeOwners,
        lastPushApproval = lastPushApproval || other.lastPushApproval,
        resolvedConversations = resolvedConversations || other.resolvedConversations,
        checks = checks + other.checks,
        upToDate = upToDate || other.upToDate,
        signedCommits = signedCommits || other.signedCommits,
        linearHistory = linearHistory || other.linearHistory,
        deployments = deployments + other.deployments,
        mergeMethods = when {
            mergeMethods == null -> other.mergeMethods
            other.mergeMethods == null -> mergeMethods
            else -> mergeMethods intersect other.mergeMethods
        },
    )
}

/** An entry of `GET /repos/{owner}/{repo}/rules/branches/{branch}`. */
@Serializable
data class RuleResponse(val type: String, val parameters: Parameters? = null) {

    /** The parameters of all types of rules that matter for pull requests. */
    @Serializable
    data class Parameters(
        val requiredApprovingReviewCount: Int = 0,
        val requireCodeOwnerReview: Boolean = false,
        val requireLastPushApproval: Boolean = false,
        val requiredReviewThreadResolution: Boolean = false,
        val allowedMergeMethods: List<String>? = null,
        val requiredStatusChecks: List<RequiredCheck> = emptyList(),
        val strictRequiredStatusChecksPolicy: Boolean = false,
        val requiredDeploymentEnvironments: List<String> = emptyList(),
    )

    @Serializable
    data class RequiredCheck(val context: String)

    fun toRules(): BranchRules {
        val parameters = parameters ?: Parameters()
        return when (type) {
            "pull_request" -> BranchRules(
                approvals = parameters.requiredApprovingReviewCount,
                codeOwners = parameters.requireCodeOwnerReview,
                lastPushApproval = parameters.requireLastPushApproval,
                resolvedConversations = parameters.requiredReviewThreadResolution,
                mergeMethods = parameters.allowedMergeMethods?.mapNotNull { it.toMergeMethod() }?.toSet(),
            )
            "required_status_checks" -> BranchRules(
                checks = parameters.requiredStatusChecks.map { it.context }.toSet(),
                upToDate = parameters.strictRequiredStatusChecksPolicy,
            )
            "required_signatures" -> BranchRules(signedCommits = true)
            "required_linear_history" -> BranchRules(
                linearHistory = true,
                mergeMethods = setOf(PullRequestMergeMethod.SQUASH, PullRequestMergeMethod.REBASE),
            )
            "required_deployments" -> BranchRules(deployments = parameters.requiredDeploymentEnvironments.toSet())
            else -> BranchRules()
        }
    }

    private fun String.toMergeMethod() = PullRequestMergeMethod.knownEntries.firstOrNull { it.name.equals(this, ignoreCase = true) }
}
