package io.github.kuucheen.bettergithub.feature.reposettings.rules

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.OnReturn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** All rulesets, or only those for tags, which replaced the protected tags of the past. */
@Composable
fun RulesetsScreen(repo: RepoId, onlyTags: Boolean, model: RulesetsModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val canChange = rememberRepoHeader(repo)?.canAdminister == true
    val targets = if (onlyTags) listOf(RulesetTarget.Tag) else listOf(RulesetTarget.Branch, RulesetTarget.Tag, RulesetTarget.Push)
    val section = if (onlyTags) SettingsSection.Tags else SettingsSection.Rules
    var deleting by remember { mutableStateOf<RulesetSummary?>(null) }
    var disabling by remember { mutableStateOf<RulesetSummary?>(null) }
    val toggle = { ruleset: RulesetSummary ->
        if (ruleset.enforcement == Enforcement.Disabled.api) model.setEnforcement(ruleset, Enforcement.Active) else disabling = ruleset
    }
    val open = { detail: String -> navigator.navigate(SettingsSection.Rules.route(repo, detail)) }
    val creations = targets.map { target -> MenuItem(
        "New ${target.title.lowercase()} ruleset", target.icon(),
    ) { open(newRuleset(target)) } }
    OnReturn { model.rulesets.refresh() }
    SettingsPage(
        section.title, repo, SettingsSection.Rules.path, model,
        actions = { if (canChange) ActionMenu(creations) { show -> IconButton(Octicons.Plus16, "New ruleset", show) } },
    ) {
        LoadContent(model.rulesets, placeholder = { CardsPlaceholder() }) { all ->
            val rulesets = all.filter { !onlyTags || it.target == RulesetTarget.Tag.api }
            SettingsColumn {
                if (rulesets.isEmpty()) {
                    Blankslate(
                        if (onlyTags) "No tags are protected" else "You haven't created any rulesets",
                        description = if (onlyTags) {
                            "Create a tag ruleset to define who can create, update and delete matching tags."
                        } else {
                            "Define whether collaborators can delete or force push and set requirements for any pushes, such as passing " +
                                "status checks or a linear commit history."
                        },
                        icon = Octicons.RepoPush24,
                        action = if (canChange) ({ Button(
                            creations.first().text, creations.first().onClick, variant = ButtonVariant.Primary,
                        ) }) else null,
                    )
                }
                Rulesets("Repository rulesets", rulesets.filter { it.isOwn }, canChange, open, toggle) { deleting = it }
                Rulesets("Managed by the organization or enterprise", rulesets.filter { !it.isOwn }, false, open, toggle) { deleting = it }
            }
        }
    }
    disabling?.let { ruleset ->
        ConfirmDialog(
            "Disable ruleset", "The rules of \"${ruleset.name}\" will not be enforced until you enable it again.", "Disable",
            { model.setEnforcement(ruleset, Enforcement.Disabled) }, { disabling = null }, danger = true,
        )
    }
    deleting?.let { ruleset ->
        ConfirmDialog(
            "Delete ruleset", "The rules of \"${ruleset.name}\" will no longer be enforced. This can't be undone.", "Delete",
            { model.delete(ruleset) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
private fun Rulesets(
    title: String,
    rulesets: List<RulesetSummary>,
    canChange: Boolean,
    open: (String) -> Unit,
    onToggle: (RulesetSummary) -> Unit,
    onDelete: (RulesetSummary) -> Unit,
) {
    if (rulesets.isEmpty()) return
    SettingsCard(title) {
        rulesets.forEach { ruleset ->
            row {
                val enforcement = Enforcement.of(ruleset.enforcement)
                ActionListItem(
                    onClick = { open("${ruleset.id}") },
                    leading = { Octicon(RulesetTarget.of(ruleset.target).icon(), null, tint = PrimerTheme.colors.foreground.muted) },
                    trailing = if (!canChange) null else {
                        {
                            ActionMenu(
                                listOf(
                                    MenuItem("Edit", Octicons.Pencil16) { open("${ruleset.id}") },
                                    MenuItem(if (enforcement == Enforcement.Disabled) "Enable" else "Disable", Octicons.Shield16) {
                                        onToggle(ruleset)
                                    },
                                    MenuItem("Delete ruleset", Octicons.Trash16, danger = true) { onDelete(ruleset) },
                                ),
                            ) { show -> KebabButton(show, contentDescription = "Manage ${ruleset.name}") }
                        }
                    },
                ) {
                    Text(ruleset.name, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MutedText(
                        "${RulesetTarget.of(ruleset.target).title} ruleset · ${enforcement.title}" + if (ruleset.isOwn) "" else " · " +
                            "${ruleset.source}",
                    )
                }
            }
        }
    }
}

internal fun RulesetTarget.icon() = when (this) {
    RulesetTarget.Branch -> Octicons.GitBranch16
    RulesetTarget.Tag -> Octicons.Tag16
    RulesetTarget.Push -> Octicons.RepoPush16
    RulesetTarget.Repository -> Octicons.Repo16
}

private const val NEW_PREFIX = SettingsSection.NEW + "-"

private fun newRuleset(target: RulesetTarget) = NEW_PREFIX + target.api

/** Whether [detail] of an address names a new ruleset, and for what. */
internal fun newRulesetTarget(detail: String): RulesetTarget? =
    if (detail.startsWith(NEW_PREFIX)) RulesetTarget.of(detail.removePrefix(NEW_PREFIX)) else null
