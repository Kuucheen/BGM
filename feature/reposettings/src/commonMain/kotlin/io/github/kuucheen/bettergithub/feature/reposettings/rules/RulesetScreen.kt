package io.github.kuucheen.bettergithub.feature.reposettings.rules

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.reposettings.ActorPicker
import io.github.kuucheen.bettergithub.feature.reposettings.ActorScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.CloseWhenDone
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsForm
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.branches.rememberIsInOrganization
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val bypassModes = listOf(
    Choice("always", "Always allow"),
    Choice("pull_request", "For pull requests only"),
    Choice("exempt", "Exempt", "Rules are not run at all"),
)

/** One ruleset, which administrators can change unless it belongs to the organization. [id] is null for a new one. */
@Composable
fun RulesetScreen(
    repo: RepoId,
    id: Long?,
    newTarget: RulesetTarget = RulesetTarget.Branch,
    model: RulesetModel = koinViewModel { parametersOf(repo, id, newTarget) },
) {
    val running by model.running.collectAsStateWithLifecycle()
    val loaded by model.form.state.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    val header = rememberRepoHeader(repo)
    val canChange = header?.canAdminister == true && loaded.valueOrNull?.original?.isOwn == true
    val menu = if (canChange && id != null) listOf(
        MenuItem("Delete ruleset", Octicons.Trash16, danger = true) { deleting = true },
    ) else emptyList()
    CloseWhenDone(model)
    SettingsPage(if (id == null) "New ruleset" else "Ruleset", repo, SettingsSection.Rules.path + "/${id ?: ""}", model, menu) {
        LoadContent(model.form, placeholder = { CardsPlaceholder() }) { form ->
            if (header == null) {
                CardsPlaceholder()
            } else if (!canChange) {
                SettingsColumn { RulesetSummaryCards(form.original, model) }
            } else {
                Column {
                    SettingsForm(
                        submitText = if (id == null) "Create" else "Save changes",
                        onSubmit = { model.save(form.draft) },
                        canSubmit = (id == null || form.isChanged) && form.draft.problem == null,
                        submitting = RulesetModel.SAVE in running,
                    ) { RulesetFields(form.draft, repo, model) }
                }
            }
        }
    }
    if (deleting) {
        ConfirmDialog(
            "Delete ruleset", "Its rules will no longer be enforced. This can't be undone.", "Delete", model::delete, { deleting = false },
            danger = true,
        )
    }
}

@Composable
private fun RulesetFields(ruleset: Ruleset, repo: RepoId, model: RulesetModel) {
    val problem = ruleset.problem
    if (problem != null && ruleset.name.isNotBlank()) Banner(problem, variant = BannerVariant.Warning)
    FormField("Ruleset name", required = true) { TextInput(ruleset.name, { model.edit { copy(name = it) } }) }
    SettingsCard {
        row {
            // Evaluating is for enterprises only, so it is not offered unless it is in use.
            val options = Enforcement.entries.filter { it != Enforcement.Evaluate || ruleset.enforcement == it.api }
            ChoiceRow(
                "Enforcement status", options.map { Choice(it.api, it.title, it.description) }, ruleset.enforcement,
                { model.edit { copy(enforcement = it) } },
            )
        }
    }
    ruleset.bypassActors?.let { BypassCard(it, ruleset.kind, repo, model) }
    if (ruleset.kind == RulesetTarget.Branch || ruleset.kind == RulesetTarget.Tag) TargetCard(ruleset, model)
    SettingsCard("Rules", "Which rules should be applied?") {
        RuleType.entries.filter { ruleset.kind in it.targets }.forEach { ruleRows(it, ruleset, repo, model::edit) }
    }
    val others = ruleset.rules.filter { RuleType.of(it.type) == null }
    if (others.isNotEmpty()) {
        SettingsCard("Other rules", "These stay as they are. They can only be changed on github.com.") {
            others.forEach { row { ActionListItem(RuleType.title(it.type)) } }
        }
    }
}

@Composable
private fun BypassCard(actors: List<BypassActor>, target: RulesetTarget, repo: RepoId, model: RulesetModel) {
    val names by model.names.state.collectAsStateWithLifecycle()
    val isInOrganization = rememberIsInOrganization(repo)
    var picking by remember { mutableStateOf(false) }
    val menu = BuiltInBypass.entries
        .filter { option -> (isInOrganization || !option.onlyInOrganizations) && actors.none { it.key == option.actor.key } }
        .map { MenuItem(it.title) { model.addBypass(it.actor) } } + MenuItem("Person or team…", startsGroup = true) { picking = true }
    SettingsCard("Bypass list", "Exempt roles, teams, and apps from this ruleset by adding them to the bypass list.") {
        actors.forEach { actor ->
            row {
                val title = actor.title(names.valueOrNull.orEmpty())
                ActionListItem(
                    trailing = {
                        val allowed = bypassModes.filter {
                            it.value != "pull_request" || target == RulesetTarget.Branch && actor.actorType != BuiltInBypass.DeployKeys.actor.actorType
                        }
                        val modes = allowed.map { mode ->
                            MenuItem(mode.title, description = mode.description, selected = mode.value == actor.bypassMode) {
                                model.edit {
                                    copy(
                                        bypassActors = bypassActors?.map { if (it.key == actor.key) it.copy(bypassMode = mode.value) else it },
                                    )
                                }
                            }
                        }
                        val remove = MenuItem("Remove", Octicons.X16, danger = true, startsGroup = true) {
                            model.edit { copy(bypassActors = bypassActors?.filter { it.key != actor.key }) }
                        }
                        ActionMenu(modes + remove) { open -> KebabButton(open, contentDescription = "Change $title") }
                    },
                ) {
                    Text(title)
                    MutedText(bypassModes.firstOrNull { it.value == actor.bypassMode }?.title ?: actor.bypassMode)
                }
            }
        }
        row { ActionMenu(menu) { open -> ActionListItem("Add bypass", icon = Octicons.Plus16, onClick = open) } }
    }
    if (picking) ActorPicker(repo, "Add bypass", ActorScope.RepositoryMembers, emptyList(), model::addBypass, { picking = false })
}

@Composable
private fun TargetCard(ruleset: Ruleset, model: RulesetModel) {
    val kind = ruleset.kind
    val things = if (kind == RulesetTarget.Tag) "tags" else "branches"
    var prompt by remember { mutableStateOf<Boolean?>(null) }
    fun include(ref: String) = model.edit { withRefs(included = (included + ref).distinct()) }
    SettingsCard("Target $things", "Which $things should be matched?") {
        ruleset.included.forEach { ref -> row { RefRow(
            "Include", kind.refTitle(ref),
        ) { model.edit { withRefs(included = included - ref) } } } }
        ruleset.excluded.forEach { ref -> row { RefRow(
            "Exclude", kind.refTitle(ref),
        ) { model.edit { withRefs(excluded = excluded - ref) } } } }
        if (ruleset.included.isEmpty()) row { ActionListItem("This ruleset does not target any $things yet", icon = Octicons.Alert16) }
        row {
            val menu = listOfNotNull(
                if (kind == RulesetTarget.Branch) MenuItem("Include default branch") { include(DEFAULT_BRANCH) } else null,
                MenuItem("Include all $things") { include(ALL_REFS) },
                MenuItem("Include by pattern") { prompt = true },
                MenuItem("Exclude by pattern") { prompt = false },
            )
            ActionMenu(menu) { open -> ActionListItem("Add target", icon = Octicons.Plus16, onClick = open) }
        }
    }
    prompt?.let { including ->
        PromptDialog(
            if (including) "Include by pattern" else "Exclude by pattern", "Naming pattern", "Add", { pattern ->
                val ref = kind.toRef(pattern)
                if (including) include(ref) else model.edit { withRefs(excluded = (excluded + ref).distinct()) }
            }, { prompt = null }, hint = "Use * for any characters except a slash, and ** for all of them", placeholder = "release/*",
        )
    }
}

@Composable
private fun RefRow(kind: String, title: String, onRemove: () -> Unit) {
    ActionListItem(trailing = { IconButton(Octicons.X16, "Remove $title", onRemove) }) {
        Text(title, style = PrimerTheme.typography.codeBlock)
        MutedText(kind)
    }
}

/** What a ruleset does, for those who can't change it. */
@Composable
private fun RulesetSummaryCards(ruleset: Ruleset, model: RulesetModel) {
    val names by model.names.state.collectAsStateWithLifecycle()
    val muted = PrimerTheme.colors.foreground.muted
    SettingsCard {
        row {
            ActionListItem(
                ruleset.name, icon = ruleset.kind.icon(),
                description = Enforcement.of(ruleset.enforcement).let { "${it.title}: ${it.description}" },
            )
        }
        if (!ruleset.isOwn) row { ActionListItem("Managed by ${ruleset.source}", icon = Octicons.Organization16) }
    }
    if (ruleset.included.isNotEmpty() || ruleset.excluded.isNotEmpty()) {
        SettingsCard("Targets") {
            ruleset.included.forEach { row { RefSummary("Include", ruleset.kind.refTitle(it)) } }
            ruleset.excluded.forEach { row { RefSummary("Exclude", ruleset.kind.refTitle(it)) } }
        }
    }
    val actors = ruleset.bypassActors.orEmpty()
    if (actors.isNotEmpty()) {
        SettingsCard("Bypass list") {
            actors.forEach { actor ->
                row {
                    ActionListItem(
                        actor.title(names.valueOrNull.orEmpty()),
                        description = bypassModes.firstOrNull { it.value == actor.bypassMode }?.title,
                    )
                }
            }
        }
    }
    SettingsCard("Rules") { ruleset.rules.forEach { rule -> row { RuleSummary(rule, muted) } } }
}

@Composable
private fun RefSummary(kind: String, title: String) = ActionListItem {
    Text(title, style = PrimerTheme.typography.codeBlock)
    MutedText(kind)
}

@Composable
private fun RuleSummary(rule: Rule, tint: Color) {
    ActionListItem(leading = { Octicon(Octicons.Check16, null, tint = tint) }) {
        Text(RuleType.title(rule.type))
        val details = rule.details()
        if (details.isNotEmpty()) MutedText(details.joinToString("\n"))
    }
}
