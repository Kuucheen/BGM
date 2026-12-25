package io.github.kuucheen.bettergithub.feature.reposettings.actions

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ActionsPermissions(val enabled: Boolean, val allowedActions: String? = null, val shaPinningRequired: Boolean? = null) {
    /** What GitHub didn't tell is left out, because sending a guess could turn a protection off. */
    fun toBody(): JsonObject = jsonBody(
        "enabled" to enabled,
        // While Actions are disabled there is nothing else to decide.
        "allowed_actions" to allowedActions.takeIf { enabled },
        "sha_pinning_required" to shaPinningRequired.takeIf { enabled },
    )
}

@Serializable
data class SelectedActions(
    val githubOwnedAllowed: Boolean = false, val verifiedAllowed: Boolean = false, val patternsAllowed: List<String> = emptyList(),
) {
    fun toBody() = jsonBody(
        "github_owned_allowed" to githubOwnedAllowed, "verified_allowed" to verifiedAllowed, "patterns_allowed" to patternsAllowed,
    )
}

@Serializable
data class WorkflowPermissions(val defaultWorkflowPermissions: String, val canApprovePullRequestReviews: Boolean) {
    fun toBody() = jsonBody(
        "default_workflow_permissions" to defaultWorkflowPermissions, "can_approve_pull_request_reviews" to canApprovePullRequestReviews,
    )
}

@Serializable
data class Retention(val days: Int, val maximumAllowedDays: Int)

@Serializable
data class ForkApproval(val approvalPolicy: String)

@Serializable
data class PrivateForks(
    val runWorkflowsFromForkPullRequests: Boolean,
    val sendWriteTokensToWorkflows: Boolean = false,
    val sendSecretsAndVariables: Boolean = false,
    val requireApprovalForForkPrWorkflows: Boolean = false,
) {
    fun toBody() = jsonBody(
        "run_workflows_from_fork_pull_requests" to runWorkflowsFromForkPullRequests,
        "send_write_tokens_to_workflows" to sendWriteTokensToWorkflows,
        "send_secrets_and_variables" to sendSecretsAndVariables,
        "require_approval_for_fork_pr_workflows" to requireApprovalForForkPrWorkflows,
    )
}

@Serializable
data class OutsideAccess(val accessLevel: String)

/** Everything but [permissions] is null where it doesn't apply, for example [access] in public repositories. */
data class ActionsSettings(
    val permissions: ActionsPermissions,
    val selected: SelectedActions? = null,
    val workflows: WorkflowPermissions? = null,
    val retention: Retention? = null,
    val forkApproval: ForkApproval? = null,
    val privateForks: PrivateForks? = null,
    val access: OutsideAccess? = null,
)

class ActionsModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/actions/permissions"

    val settings: Loader<ActionsSettings> = freshLoader {
        val permissions = github.get<ActionsPermissions>(path)
        if (permissions.enabled) loadDetails(permissions) else ActionsSettings(permissions)
    }

    private suspend fun loadDetails(permissions: ActionsPermissions): ActionsSettings = coroutineScope {
        val selected = async {
            if (permissions.allowedActions == SELECTED) optional { github.get<SelectedActions>("$path/selected-actions") } else null
        }
        val workflows = async { optional { github.get<WorkflowPermissions>("$path/workflow") } }
        val retention = async { optional { github.get<Retention>("$path/artifact-and-log-retention") } }
        val forkApproval = async { optional { github.get<ForkApproval>("$path/fork-pr-contributor-approval") } }
        val privateForks = async { optional { github.get<PrivateForks>("$path/fork-pr-workflows-private-repos") } }
        val access = async { optional { github.get<OutsideAccess>("$path/access") } }
        ActionsSettings(
            permissions, selected.await(), workflows.await(), retention.await(), forkApproval.await(), privateForks.await(), access.await(),
        )
    }

    /** Turning Actions on, or limiting them, brings up settings that have to be loaded first. */
    fun setPermissions(new: ActionsPermissions) {
        val old = settings.state.value.valueOrNull?.permissions ?: return
        settings.change("permissions", old, new, { copy(permissions = it) }) {
            github.put<Unit>(path, new.toBody())
            if (new.enabled != old.enabled || new.allowedActions != old.allowedActions) settings.reload()
        }
    }

    /** Only says that they are off, so that nothing else changes until they are turned on again. */
    fun disable() {
        val current = settings.state.value.valueOrNull?.permissions ?: return
        setPermissions(current.copy(enabled = false))
    }

    fun setSelected(old: SelectedActions, new: SelectedActions) =
        settings.change("selected", old, new, { copy(selected = it) }) { github.put<Unit>("$path/selected-actions", new.toBody()) }

    fun setWorkflows(old: WorkflowPermissions, new: WorkflowPermissions) =
        settings.change("workflows", old, new, { copy(workflows = it) }) { github.put<Unit>("$path/workflow", new.toBody()) }

    fun setRetention(old: Retention, days: Int) = settings.change("retention", old, old.copy(days = days), { copy(retention = it) }) {
        github.put<Unit>("$path/artifact-and-log-retention", jsonBody("days" to days))
    }

    fun setForkApproval(old: ForkApproval, policy: String) =
        settings.change("fork_approval", old, ForkApproval(policy), { copy(forkApproval = it) }) {
            github.put<Unit>("$path/fork-pr-contributor-approval", jsonBody("approval_policy" to policy))
        }

    fun setPrivateForks(old: PrivateForks, new: PrivateForks) =
        settings.change("private_forks", old, new, { copy(privateForks = it) }) {
            github.put<Unit>("$path/fork-pr-workflows-private-repos", new.toBody())
        }

    fun setAccess(old: OutsideAccess, level: String) = settings.change("access", old, OutsideAccess(level), { copy(access = it) }) {
        github.put<Unit>("$path/access", jsonBody("access_level" to level))
    }

    companion object {
        const val SELECTED = "selected"
    }
}

@Serializable
data class RunnerLabel(val name: String)

@Serializable
data class Runner(
    val id: Long, val name: String, val os: String, val status: String, val busy: Boolean, val labels: List<RunnerLabel> = emptyList(),
)

class RunnersModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/actions/runners"

    val runners: Pager<Runner> = pager(Runner::id) { github.getPage(path, it, itemsKey = "runners") }

    fun remove(runner: Runner) {
        val before = runners.state.value.items
        runners.update { it - runner }
        action("remove:${runner.id}", onError = { runners.update { before } }) { github.delete("$path/${runner.id}") }
    }
}
