package io.github.kuucheen.bettergithub.feature.reposettings.actions

// What gets less safe by replacing settings with new ones, in words for the question that is asked before, or null if nothing does.

/** From strict to lax. */
private val policiesByRisk = listOf("local_only", ActionsModel.SELECTED, "all")
private val approvalsByRisk = listOf("all_external_contributors", "first_time_contributors", "first_time_contributors_new_to_github")
private val audiencesByRisk = listOf("none", "user", "organization", "enterprise")

internal fun ActionsPermissions.weakening(new: ActionsPermissions): String? = when {
    !enabled || !new.enabled -> null
    allowedActions != null && policiesByRisk.indexOf(new.allowedActions) > policiesByRisk.indexOf(allowedActions) ->
        "Workflows will be able to run actions that are blocked now."
    shaPinningRequired == true && new.shaPinningRequired != true ->
        "Workflows will be able to use actions by tag or branch, whose code can change at any time."
    else -> null
}

internal fun SelectedActions.weakening(new: SelectedActions): String? {
    val unblocked = patternsAllowed.filter { it.startsWith("!") } - new.patternsAllowed.toSet()
    return when {
        !githubOwnedAllowed && new.githubOwnedAllowed -> "Workflows will be able to run every action created by GitHub."
        !verifiedAllowed && new.verifiedAllowed -> "Workflows will be able to run every action of verified creators."
        unblocked.isNotEmpty() -> "${unblocked.joinToString { it.removePrefix("!") }} will no longer be blocked."
        else -> null
    }
}

internal fun ForkApproval.weakening(policy: String): String? =
    if (approvalsByRisk.indexOf(policy) > approvalsByRisk.indexOf(approvalPolicy)) {
        "Workflows will run for pull requests of more people without anybody looking at them first."
    } else {
        null
    }

internal fun PrivateForks.weakening(new: PrivateForks): String? = when {
    !runWorkflowsFromForkPullRequests && new.runWorkflowsFromForkPullRequests ->
        "Everybody who can read this repository will be able to run workflows with changes of their own."
    !sendWriteTokensToWorkflows && new.sendWriteTokensToWorkflows ->
        "Everybody who can read this repository will be able to change it with a workflow in a pull request."
    !sendSecretsAndVariables && new.sendSecretsAndVariables ->
        "Everybody who can read this repository will be able to get its secrets with a workflow in a pull request."
    requireApprovalForForkPrWorkflows && !new.requireApprovalForForkPrWorkflows ->
        "Workflows of pull requests from forks will run without anybody looking at them first."
    else -> null
}

internal fun WorkflowPermissions.weakening(new: WorkflowPermissions): String? = when {
    defaultWorkflowPermissions == "read" && new.defaultWorkflowPermissions != "read" ->
        "Every workflow that doesn't ask for less will be able to change this repository."
    !canApprovePullRequestReviews && new.canApprovePullRequestReviews ->
        "Workflows will be able to approve pull requests, which can count as a required review."
    else -> null
}

internal fun OutsideAccess.weakening(level: String): String? =
    if (audiencesByRisk.indexOf(level) > audiencesByRisk.indexOf(accessLevel)) {
        "Workflows in more repositories will be able to use the code of this one."
    } else {
        null
    }
