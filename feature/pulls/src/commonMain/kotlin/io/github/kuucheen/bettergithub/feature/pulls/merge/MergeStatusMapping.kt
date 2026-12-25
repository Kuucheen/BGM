package io.github.kuucheen.bettergithub.feature.pulls.merge

import io.github.kuucheen.bettergithub.core.conversation.pullSubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullMergeStatusQuery
import io.ktor.client.request.request

private val WRITE = setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)

fun PullMergeStatusQuery.Repository.toMergeStatus(rulesets: BranchRules): MergeStatus {
    val pull = pullRequest ?: throw GitHubException.NotFound()
    val rules = rulesets + (pull.baseRef?.refUpdateRule?.toRules() ?: BranchRules())
    return MergeStatus(
        pullId = pull.id,
        state = pullSubjectState(pull.state, pull.isDraft, pull.isInMergeQueue),
        headSha = pull.headRefOid,
        baseBranch = pull.baseRefName,
        head = pull.toHeadBranch(),
        mergeable = pull.mergeable,
        mergeState = pull.mergeStateStatus,
        reviews = pull.toReviewStatus(),
        unresolvedConversations = pull.reviewThreads.nodes.orEmpty().count { it?.isResolved == false },
        rules = rules,
        permissions = MergePermissions(
            canMerge = !isArchived && viewerPermission in WRITE,
            canUpdate = pull.viewerCanUpdate,
            canUpdateBranch = pull.viewerCanUpdateBranch,
            canBypass = pull.viewerCanMergeAsAdmin,
            canEnableAutoMerge = pull.viewerCanEnableAutoMerge,
            canDisableAutoMerge = pull.viewerCanDisableAutoMerge,
            canJumpQueue = viewerPermission == RepositoryPermission.ADMIN,
            canClose = pull.viewerCanClose,
            canReopen = pull.viewerCanReopen,
        ),
        methods = allowedMethods(rules),
        messages = mapOf(
            PullRequestMergeMethod.MERGE to CommitText(pull.mergeTitle, pull.mergeBody),
            PullRequestMergeMethod.SQUASH to CommitText(pull.squashTitle, pull.squashBody),
        ),
        commitEmails = viewerPossibleCommitEmails.orEmpty(),
        autoMerge = pull.autoMergeRequest?.let { AutoMerge(it.mergeMethod, it.enabledBy?.login) },
        queue = pull.mergeQueue?.takeIf { pull.isMergeQueueEnabled }?.let {
            MergeQueue(it.url, it.configuration?.mergeMethod, pull.mergeQueueEntry?.position, pull.mergeQueueEntry?.estimatedTimeToMerge)
        },
        isStacked = pull.stack != null,
    )
}

/** The methods the repository and the rules of the branch allow, the user's usual one first. */
private fun PullMergeStatusQuery.Repository.allowedMethods(rules: BranchRules): List<PullRequestMergeMethod> = listOfNotNull(
    PullRequestMergeMethod.MERGE.takeIf { mergeCommitAllowed },
    PullRequestMergeMethod.SQUASH.takeIf { squashMergeAllowed },
    PullRequestMergeMethod.REBASE.takeIf { rebaseMergeAllowed },
).filter { rules.mergeMethods == null || it in rules.mergeMethods }.sortedByDescending { it == viewerDefaultMergeMethod }

private fun PullMergeStatusQuery.RefUpdateRule.toRules() = BranchRules(
    approvals = requiredApprovingReviewCount ?: 0,
    codeOwners = requiresCodeOwnerReviews,
    resolvedConversations = requiresConversationResolution,
    checks = requiredStatusCheckContexts.orEmpty().filterNotNull().toSet(),
    signedCommits = requiresSignatures,
    linearHistory = requiresLinearHistory,
)

private fun PullMergeStatusQuery.PullRequest.toHeadBranch() = HeadBranch(
    name = headRefName,
    repo = headRepository?.let { RepoId(it.owner.login, it.name) },
    repoId = headRepository?.id,
    refId = headRef?.id,
    canDelete = viewerCanDeleteHeadRef,
    canPush = headRepository?.viewerPermission in WRITE,
)

private fun PullMergeStatusQuery.PullRequest.toReviewStatus(): ReviewStatus {
    val reviews = latestOpinionatedReviews?.nodes.orEmpty().filterNotNull()
    val requests = reviewRequests?.nodes.orEmpty().filterNotNull().mapNotNull { request ->
        val reviewer = request.requestedReviewer
        val name = reviewer?.onUser?.login ?: reviewer?.onBot?.login ?: reviewer?.onMannequin?.login
            ?: reviewer?.onTeam?.name ?: reviewer?.onEnterpriseTeam?.name
        name?.let { it to request.asCodeOwner }
    }
    return ReviewStatus(
        decision = reviewDecision,
        approvedBy = reviews.filter { it.state == PullRequestReviewState.APPROVED }.map { it.author?.login ?: "ghost" },
        changesRequestedBy = reviews.filter { it.state == PullRequestReviewState.CHANGES_REQUESTED }.map { it.author?.login ?: "ghost" },
        awaiting = requests.map { it.first },
        awaitingCodeOwners = requests.filter { it.second }.map { it.first },
    )
}
