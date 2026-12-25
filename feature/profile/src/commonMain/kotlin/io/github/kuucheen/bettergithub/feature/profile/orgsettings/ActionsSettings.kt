package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class ActionsPermissions(val enabledRepositories: String, val allowedActions: String? = null, val shaPinningRequired: Boolean = false)

@Serializable
data class WorkflowPermissions(val defaultWorkflowPermissions: String, val canApprovePullRequestReviews: Boolean)

data class ActionsPolicy(val permissions: ActionsPermissions, val workflows: WorkflowPermissions)

class ActionsSettingsModel(org: String, private val github: GitHubClient) : ScreenModel() {
    private val path = "/orgs/$org/actions/permissions"

    val policy: Loader<ActionsPolicy> = freshLoader { ActionsPolicy(github.get(path), github.get("$path/workflow")) }

    fun change(permissions: ActionsPermissions) = change({ it.copy(permissions = permissions) }) {
        // While Actions are disabled there is nothing else to decide.
        val isEnabled = permissions.enabledRepositories != DISABLED
        github.put<Unit>(
            path,
            jsonBody(
                "enabled_repositories" to permissions.enabledRepositories,
                "allowed_actions" to permissions.allowedActions.takeIf { isEnabled },
                "sha_pinning_required" to permissions.shaPinningRequired.takeIf { isEnabled },
            ),
        )
    }

    fun change(workflows: WorkflowPermissions) = change({ it.copy(workflows = workflows) }) {
        github.put<Unit>(
            "$path/workflow",
            jsonBody(
                "default_workflow_permissions" to workflows.defaultWorkflowPermissions,
                "can_approve_pull_request_reviews" to workflows.canApprovePullRequestReviews,
            ),
        )
    }

    private fun change(apply: (ActionsPolicy) -> ActionsPolicy, request: suspend () -> Unit) {
        val before = policy.state.value.valueOrNull ?: return
        policy.update(apply)
        action(CHANGE, onError = { policy.update { before } }, block = request)
    }

    companion object {
        const val DISABLED = "none"
        const val SELECTED = "selected"
        private const val CHANGE = "change"
    }
}

private val repositoryChoices = listOf(
    Choice("all", "All repositories"),
    Choice(ActionsSettingsModel.SELECTED, "Selected repositories", "Choose which ones on the web."),
    Choice(ActionsSettingsModel.DISABLED, "Disabled", "No repository can run workflows."),
)

private fun actionChoices(org: String) = listOf(
    Choice("all", "Allow all actions and reusable workflows", "No matter who made them or where they are defined."),
    Choice("local_only", "Allow $org actions and reusable workflows", "Only those defined in a repository of $org."),
    Choice(ActionsSettingsModel.SELECTED, "Allow $org, and select others", "Choose on the web which others are allowed."),
)

private val tokenChoices = listOf(
    Choice("write", "Read and write permissions", "Workflows can read and write everything in their repository."),
    Choice("read", "Read repository contents and packages", "Workflows can only read the contents and packages of their repository."),
)

@Composable
internal fun ActionsSettings(org: String, model: ActionsSettingsModel = koinViewModel { parametersOf(org) }) {
    OrgSettingsPage(org, OrgSettingsSection.Actions, model) {
        LoadContent(model.policy, placeholder = { CardsPlaceholder() }) { (permissions, workflows) ->
            SettingsColumn {
                Policies(org, permissions, model)
                SettingsCard("Workflow permissions", "The default permissions of GITHUB_TOKEN when workflows run.") {
                    ChoiceRow("Permissions", tokenChoices, workflows.defaultWorkflowPermissions) {
                        model.change(workflows.copy(defaultWorkflowPermissions = it.value))
                    }
                    Divider()
                    SwitchRow(
                        "Allow GitHub Actions to create and approve pull requests",
                        workflows.canApprovePullRequestReviews,
                        { model.change(workflows.copy(canApprovePullRequestReviews = it)) },
                    )
                }
                SettingsCard("More on the web") {
                    WebsiteRow("Artifacts, forks and runners", org, OrgSettingsSection.Actions.path)
                }
            }
        }
    }
}

@Composable
private fun Policies(org: String, permissions: ActionsPermissions, model: ActionsSettingsModel) {
    var isDisabling by remember { mutableStateOf(false) }
    if (isDisabling) {
        ConfirmDialog(
            title = "Disable GitHub Actions for $org?",
            text = "Workflows stop running in all repositories of $org.",
            confirmText = "Disable Actions",
            onConfirm = { model.change(permissions.copy(enabledRepositories = ActionsSettingsModel.DISABLED)) },
            onDismiss = { isDisabling = false },
            danger = true,
        )
    }
    SettingsCard("Policies", "Which repositories can use GitHub Actions, and which actions they can use.") {
        ChoiceRow("Repositories", repositoryChoices, permissions.enabledRepositories) {
            if (it.value == ActionsSettingsModel.DISABLED && permissions.enabledRepositories != it.value) {
                isDisabling = true
            } else {
                model.change(permissions.copy(enabledRepositories = it.value))
            }
        }
        if (permissions.enabledRepositories != ActionsSettingsModel.DISABLED) {
            Divider()
            ChoiceRow("Actions", actionChoices(org), permissions.allowedActions ?: "all") {
                model.change(permissions.copy(allowedActions = it.value))
            }
            Divider()
            SwitchRow(
                "Require actions to be pinned to a full-length commit SHA",
                permissions.shaPinningRequired,
                { model.change(permissions.copy(shaPinningRequired = it)) },
            )
        }
    }
}
