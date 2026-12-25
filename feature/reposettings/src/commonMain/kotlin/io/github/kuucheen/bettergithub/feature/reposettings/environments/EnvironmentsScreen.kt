package io.github.kuucheen.bettergithub.feature.reposettings.environments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.reposettings.ActorPicker
import io.github.kuucheen.bettergithub.feature.reposettings.ActorScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.OnReturn
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChange
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChangeDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import io.github.kuucheen.bettergithub.feature.reposettings.actors
import io.github.kuucheen.bettergithub.feature.reposettings.choices
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Below the address of an environment. */
internal const val ENVIRONMENT_SECRETS = "secrets"
internal const val ENVIRONMENT_VARIABLES = "variables"

@Composable
fun EnvironmentsScreen(repo: RepoId, model: EnvironmentsModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<EnvironmentResponse?>(null) }
    val open = { name: String -> navigator.navigate(SettingsSection.Environments.route(repo, name.encodeSegment())) }
    OnReturn { model.environments.refresh() }
    SettingsPage(
        "Environments", repo, SettingsSection.Environments.path, model,
        actions = { IconButton(Octicons.Plus16, "New environment", { creating = true }) },
    ) {
        PagedList(
            pager = model.environments,
            key = { "environment:${it.name}" },
            empty = {
                Blankslate(
                    "There are no environments for this repository",
                    description = "Environments protect deployments with approvals, wait timers and secrets of their own.",
                    icon = Octicons.Server24,
                ) { Button("New environment", { creating = true }, variant = ButtonVariant.Primary) }
            },
        ) { environment ->
            ActionListItem(
                environment.name,
                description = plural(environment.protectionRules.size, "protection rule"),
                icon = Octicons.Server16,
                onClick = { open(environment.name) },
                trailing = {
                    ActionMenu(
                        listOf(
                            MenuItem("Configure", Octicons.Gear16) { open(environment.name) },
                            MenuItem("Delete environment", Octicons.Trash16, danger = true) { deleting = environment },
                        ),
                    ) { show -> KebabButton(show, contentDescription = "Manage ${environment.name}") }
                },
            )
        }
    }
    if (creating) {
        PromptDialog(
            "New environment", "Name", "Configure environment", { name -> model.create(name) { open(name) } }, { creating = false },
            isValid = { it.length <= 255 },
        )
    }
    deleting?.let { environment ->
        ConfirmDialog(
            "Delete ${environment.name}",
            "Its secrets, variables and protection rules will be deleted too. Workflows waiting for it will fail.",
            "Delete environment", { model.delete(environment) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
fun EnvironmentScreen(repo: RepoId, name: String, model: EnvironmentModel = koinViewModel { parametersOf(repo, name) }) {
    val navigator = LocalNavigator.current
    val open = { page: String -> navigator.navigate(SettingsSection.Environments.route(repo, "${name.encodeSegment()}/$page")) }
    var risky by remember { mutableStateOf<RiskyChange?>(null) }
    RiskyChangeDialog(risky) { risky = null }
    SettingsPage(name, repo, SettingsSection.Environments.path, model) {
        LoadContent(model.rules, placeholder = { CardsPlaceholder() }) { rules ->
            SettingsColumn {
                val change: ChangeRules = { change ->
                    val weakening = rules.weakening(rules.change())
                    if (weakening == null) {
                        model.change(change)
                    } else {
                        risky = RiskyChange("Weaken the protection of $name?", weakening, "Change") { model.change(change) }
                    }
                }
                ReviewersCard(repo, rules, change)
                ProtectionCard(rules, change)
                RefsCard(rules, model, change)
                SettingsCard("Secrets and variables", "Only jobs that run in this environment can use them.") {
                    row { NavigationRow("Environment secrets", Octicons.Lock16, { open(ENVIRONMENT_SECRETS) }) }
                    row { NavigationRow("Environment variables", Octicons.Note16, { open(ENVIRONMENT_VARIABLES) }) }
                }
            }
        }
    }
}

private typealias ChangeRules = (EnvironmentRules.() -> EnvironmentRules) -> Unit

@Composable
private fun ReviewersCard(repo: RepoId, rules: EnvironmentRules, change: ChangeRules) {
    var picking by rememberSaveable { mutableStateOf(false) }
    SettingsCard(
        "Required reviewers",
        "Up to six people or teams. One of them has to approve workflow runs before they can deploy to this environment.",
    ) {
        actors(
            rules.reviewers, "Add up to ${MAX_REVIEWERS - rules.reviewers.size} more reviewers", { picking = true },
            { actor -> change { copy(reviewers = reviewers - actor) } }, canAdd = rules.reviewers.size < MAX_REVIEWERS,
        )
        if (rules.reviewers.isNotEmpty()) {
            row {
                SwitchRow(
                    "Prevent self-review", rules.preventsSelfReview, { change { copy(preventsSelfReview = it) } },
                    description = "Require a different approver than the user who triggered the workflow run.",
                )
            }
        }
    }
    if (picking) {
        ActorPicker(
            repo, "Required reviewers", ActorScope.RepositoryMembers, rules.reviewers,
            { change { copy(reviewers = reviewers + it) } },
            { picking = false },
        )
    }
}

@Composable
private fun ProtectionCard(rules: EnvironmentRules, change: ChangeRules) {
    var editing by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Deployment protection rules") {
        row {
            ValueRow(
                "Wait timer", if (rules.waitMinutes == 0) "Off" else plural(rules.waitMinutes, "minute"), { editing = true },
                description = "Set an amount of time to wait before allowing deployments to proceed.",
            )
        }
        if (rules.adminsCanBypass != null) row {
            SwitchRow(
                "Allow administrators to bypass configured protection rules", rules.adminsCanBypass,
                { change { copy(adminsCanBypass = it) } },
            )
        }
    }
    if (editing) {
        PromptDialog(
            "Wait timer", "Minutes", "Save", { change { copy(waitMinutes = it.toInt()) } }, { editing = false },
            "${rules.waitMinutes}",
            hint = "At most 43,200, which is 30 days. 0 turns it off.",
            isValid = { text -> text.toIntOrNull()?.let { it in 0..MAX_WAIT_MINUTES } == true },
        )
    }
}

@Composable
private fun RefsCard(rules: EnvironmentRules, model: EnvironmentModel, change: ChangeRules) {
    SettingsCard("Deployment branches and tags", "Limit what branches and tags can deploy to this environment.") {
        choices(DeployableRefs.entries.map { Choice(it, it.title, it.description) }, rules.refs) { change { copy(refs = it) } }
    }
    if (rules.refs == DeployableRefs.Selected) PatternsCard(model)
}

@Composable
private fun PatternsCard(model: EnvironmentModel) {
    val patterns by model.patterns.state.collectAsStateWithLifecycle()
    var addingTag by remember { mutableStateOf<Boolean?>(null) }
    SettingsCard("Name patterns") {
        patterns.valueOrNull.orEmpty().forEach { pattern ->
            row {
                val isTag = pattern.type == "tag"
                ActionListItem(
                    pattern.name, icon = if (isTag) Octicons.Tag16 else Octicons.GitBranch16,
                    trailing = { IconButton(Octicons.X16, "Remove ${pattern.name}", { model.remove(pattern) }) },
                )
            }
        }
        row {
            ActionMenu(
                listOf(
                    MenuItem("Branch", Octicons.GitBranch16) { addingTag = false }, MenuItem("Tag", Octicons.Tag16) { addingTag = true },
                ),
            ) { show -> ActionListItem("Add deployment branch or tag rule", icon = Octicons.Plus16, onClick = show) }
        }
    }
    addingTag?.let { isTag ->
        PromptDialog(
            if (isTag) "Allow a tag" else "Allow a branch", "Name pattern", "Add rule", { model.addPattern(it, isTag) },
            { addingTag = null },
            placeholder = if (isTag) "v*" else "release/*",
        )
    }
}

private const val MAX_REVIEWERS = 6
private const val MAX_WAIT_MINUTES = 43_200
