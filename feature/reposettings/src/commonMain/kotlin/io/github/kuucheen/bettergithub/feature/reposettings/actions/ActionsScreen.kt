package io.github.kuucheen.bettergithub.feature.reposettings.actions

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.reposettings.CardCheckbox
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChange
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChangeDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import io.github.kuucheen.bettergithub.feature.reposettings.branches.rememberIsInOrganization
import io.github.kuucheen.bettergithub.feature.reposettings.choices
import io.github.kuucheen.bettergithub.feature.reposettings.settingsUrl
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Below the address of the settings for Actions. */
internal const val RUNNERS = "runners"

private const val DISABLED = "disabled"

private fun policies(owner: String) = listOf(
    Choice(
        "all", "Allow all actions and reusable workflows",
        "Any action or reusable workflow can be used, regardless of who authored it or where it is defined.",
    ),
    Choice(DISABLED, "Disable actions", "The Actions tab is hidden and no workflows can run."),
    Choice("local_only", "Allow $owner actions and reusable workflows", "Only those defined in a repository of $owner can be used."),
    Choice(
        ActionsModel.SELECTED, "Allow $owner, and select non-$owner, actions and reusable workflows",
        "Those that match the criteria below can be used too.",
    ),
)

private val approvalPolicies = listOf(
    Choice(
        "first_time_contributors_new_to_github", "Require approval for first-time contributors who are new to GitHub",
        "Only first-time contributors who recently created a GitHub account will require approval to run workflows.",
    ),
    Choice(
        "first_time_contributors", "Require approval for first-time contributors",
        "Only users who have never had a commit or pull request merged will require approval.",
    ),
    Choice(
        "all_external_contributors", "Require approval for all external contributors",
        "All users that are not a member or owner of this repository will require approval.",
    ),
)

private val tokenPermissions = listOf(
    Choice("write", "Read and write permissions", "Workflows have read and write permissions in the repository for all scopes."),
    Choice(
        "read", "Read repository contents and packages permissions",
        "Workflows have read permissions in the repository for the contents and packages scopes only.",
    ),
)

private fun accessLevels(owner: String) = listOf(
    Choice("none", "Not accessible", "Workflows in other repositories cannot access this repository."),
    Choice("user", "Accessible from repositories owned by $owner", "Workflows of $owner's other private repositories can use it."),
    Choice(
        "organization", "Accessible from repositories in the $owner organization",
        "Workflows in other private or internal repositories of $owner can use it.",
    ),
)

/** Makes a change, after asking if it makes something less safe. */
private typealias Ask = (weakening: String?, change: () -> Unit) -> Unit

@Composable
fun ActionsScreen(repo: RepoId, model: ActionsModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val isInOrganization = rememberIsInOrganization(repo)
    var disabling by rememberSaveable { mutableStateOf(false) }
    var risky by remember { mutableStateOf<RiskyChange?>(null) }
    val ask: Ask = { weakening, change ->
        if (weakening == null) change() else risky = RiskyChange("Are you sure?", weakening, "Change", change)
    }
    RiskyChangeDialog(risky) { risky = null }
    SettingsPage("Actions", repo, "actions", model) {
        LoadContent(model.settings, placeholder = { CardsPlaceholder() }) { settings ->
            val permissions = settings.permissions
            SettingsColumn {
                SettingsCard("Actions permissions") {
                    choices(policies(repo.owner), if (permissions.enabled) permissions.allowedActions ?: "all" else DISABLED) { policy ->
                        if (policy == DISABLED) {
                            disabling = permissions.enabled
                        } else {
                            val new = permissions.copy(enabled = true, allowedActions = policy)
                            ask(permissions.weakening(new)) { model.setPermissions(new) }
                        }
                    }
                    if (permissions.enabled && permissions.shaPinningRequired != null) {
                        row {
                            SwitchRow(
                                "Require actions to be pinned to a full-length commit SHA", permissions.shaPinningRequired,
                                {
                                    val new = permissions.copy(shaPinningRequired = it)
                                    ask(permissions.weakening(new)) { model.setPermissions(new) }
                                },
                            )
                        }
                    }
                }
                settings.selected?.let { SelectedCard(it, model, ask) }
                settings.retention?.let { RetentionCard(it, model) }
                settings.forkApproval?.let { approval ->
                    SettingsCard("Approval for running fork pull request workflows from contributors") {
                        choices(approvalPolicies, approval.approvalPolicy) { policy ->
                            ask(approval.weakening(policy)) { model.setForkApproval(approval, policy) }
                        }
                    }
                }
                settings.privateForks?.let { forks -> PrivateForksCard(forks) { new -> ask(forks.weakening(new)) { model.setPrivateForks(forks, new) } } }
                settings.workflows?.let { old -> WorkflowsCard(old) { new -> ask(old.weakening(new)) { model.setWorkflows(old, new) } } }
                settings.access?.let { access ->
                    SettingsCard("Access", "Control how this repository is used by GitHub Actions workflows in other repositories.") {
                        val levels = accessLevels(
                            repo.owner,
                        ).filter { it.value == "none" || (it.value == "organization") == isInOrganization }
                        choices(levels, access.accessLevel) { level -> ask(access.weakening(level)) { model.setAccess(access, level) } }
                    }
                }
                SettingsCard {
                    row {
                        NavigationRow(
                            "Self-hosted runners", Octicons.Server16, { navigator.navigate(SettingsSection.Actions.route(repo, RUNNERS)) },
                        )
                    }
                }
            }
        }
    }
    if (disabling) {
        ConfirmDialog(
            "Disable actions",
            "The Actions tab will be hidden and no workflow of this repository will run any more, including scheduled ones.",
            "Disable actions", model::disable, { disabling = false }, danger = true,
        )
    }
}

@Composable
private fun SelectedCard(selected: SelectedActions, model: ActionsModel, ask: Ask) {
    val change = { new: SelectedActions -> ask(selected.weakening(new)) { model.setSelected(selected, new) } }
    var adding by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Allowed actions and reusable workflows") {
        row {
            CardCheckbox(
                "Allow actions created by GitHub", selected.githubOwnedAllowed,
                { change(selected.copy(githubOwnedAllowed = it)) },
            )
        }
        row {
            CardCheckbox(
                "Allow actions by Marketplace verified creators", selected.verifiedAllowed,
                { change(selected.copy(verifiedAllowed = it)) },
            )
        }
        selected.patternsAllowed.forEach { pattern ->
            row {
                ActionListItem(
                    pattern,
                    trailing = {
                        IconButton(
                            Octicons.X16, "Remove $pattern",
                            { change(selected.copy(patternsAllowed = selected.patternsAllowed - pattern)) },
                        )
                    },
                )
            }
        }
        row { ActionListItem("Allow a specified action", icon = Octicons.Plus16, onClick = { adding = true }) }
    }
    if (adding) {
        PromptDialog(
            "Allow a specified action", "Action or reusable workflow", "Add",
            { change(selected.copy(patternsAllowed = (selected.patternsAllowed + it).distinct())) },
            { adding = false },
            hint = "Wildcards, tags, and SHAs are allowed. Start with ! to block a pattern.", placeholder = "octo-org/octo-repo@v2",
        )
    }
}

@Composable
private fun RetentionCard(retention: Retention, model: ActionsModel) {
    var editing by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Artifact and log retention") {
        row {
            ValueRow(
                "Keep artifacts and logs for", plural(retention.days, "day"), { editing = true },
                description = "Changes apply to new artifacts and logs only.",
            )
        }
    }
    if (editing) {
        PromptDialog(
            "Artifact and log retention", "Days", "Save", { model.setRetention(retention, it.toInt()) }, { editing = false },
            "${retention.days}",
            hint = "Between 1 and ${retention.maximumAllowedDays}",
            isValid = { text -> text.toIntOrNull()?.let { it in 1..retention.maximumAllowedDays } == true },
        )
    }
}

@Composable
private fun PrivateForksCard(forks: PrivateForks, onChange: (PrivateForks) -> Unit) {
    SettingsCard("Fork pull request workflows") {
        row {
            SwitchRow(
                "Run workflows from fork pull requests", forks.runWorkflowsFromForkPullRequests,
                { onChange(forks.copy(runWorkflowsFromForkPullRequests = it)) },
                description = "Users with read permissions can then run workflows on self-hosted runners and with a read-only token.",
            )
        }
        if (forks.runWorkflowsFromForkPullRequests) {
            row {
                CardCheckbox(
                    "Send write tokens to workflows from fork pull requests", forks.sendWriteTokensToWorkflows,
                    { onChange(forks.copy(sendWriteTokensToWorkflows = it)) },
                )
            }
            row {
                CardCheckbox(
                    "Send secrets and variables to workflows from fork pull requests", forks.sendSecretsAndVariables,
                    { onChange(forks.copy(sendSecretsAndVariables = it)) },
                )
            }
            row {
                CardCheckbox(
                    "Require approval for fork pull request workflows", forks.requireApprovalForForkPrWorkflows,
                    { onChange(forks.copy(requireApprovalForForkPrWorkflows = it)) },
                )
            }
        }
    }
}

@Composable
private fun WorkflowsCard(workflows: WorkflowPermissions, onChange: (WorkflowPermissions) -> Unit) {
    SettingsCard("Workflow permissions", "The default permissions granted to the GITHUB_TOKEN when running workflows in this repository.") {
        choices(tokenPermissions, workflows.defaultWorkflowPermissions) {
            onChange(workflows.copy(defaultWorkflowPermissions = it))
        }
        row {
            SwitchRow(
                "Allow GitHub Actions to create and approve pull requests", workflows.canApprovePullRequestReviews,
                { onChange(workflows.copy(canApprovePullRequestReviews = it)) },
            )
        }
    }
}

@Composable
fun RunnersScreen(repo: RepoId, model: RunnersModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    var removing by remember { mutableStateOf<Runner?>(null) }
    val webPath = "actions/runners"
    SettingsPage("Runners", repo, webPath, model) {
        PagedList(
            pager = model.runners,
            key = Runner::id,
            empty = {
                Blankslate(
                    "There are no runners configured",
                    description = "Learn how to add your own machine as a self-hosted runner on github.com.",
                    icon = Octicons.Server24,
                ) {
                    Button(
                        "New runner on the web", { navigator.openInBrowser(navigator.settingsUrl(repo, "$webPath/new")) },
                        trailingIcon = Octicons.LinkExternal16,
                    )
                }
            },
        ) { runner -> RunnerRow(runner) { removing = runner } }
    }
    removing?.let { runner ->
        ConfirmDialog(
            "Remove ${runner.name}", "It will no longer run jobs of this repository. The software on the machine stays installed.",
            "Remove runner",
            { model.remove(runner) }, { removing = null }, danger = true,
        )
    }
}

@Composable
private fun RunnerRow(runner: Runner, onRemove: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    val (status, color) = when {
        runner.status != "online" -> "Offline" to colors.muted
        runner.busy -> "Active" to colors.attention
        else -> "Idle" to colors.success
    }
    ActionListItem(
        leading = { Octicon(Octicons.DotFill16, null, tint = color) },
        trailing = { IconButton(Octicons.Trash16, "Remove ${runner.name}", onRemove) },
    ) {
        Text(runner.name)
        MutedText((listOf(status) + runner.labels.map { it.name }).joinToString(" · "))
    }
}
