package io.github.kuucheen.bettergithub.feature.reposettings.branches

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.OnReturn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun BranchesScreen(repo: RepoId, model: BranchesModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf<ProtectedBranches?>(null) }
    val open = { id: String -> navigator.navigate(SettingsSection.Branches.route(repo, id)) }
    OnReturn { model.rules.refresh() }
    SettingsPage(
        "Branches", repo, SettingsSection.Branches.path, model,
        actions = { IconButton(Octicons.Plus16, "Add classic branch protection rule", { open(SettingsSection.NEW) }) },
    ) {
        LoadContent(model.rules, placeholder = { CardsPlaceholder() }) { rules ->
            SettingsColumn {
                if (rules.isEmpty()) {
                    Blankslate(
                        "Classic branch protections have not been configured",
                        description = "Define branch protection rules to disable force pushing, prevent branches from being deleted, " +
                            "or require status checks before merging. Rulesets can do the same and more.",
                        icon = Octicons.GitBranch24,
                    ) { Button("Add classic rule", { open(SettingsSection.NEW) }, variant = ButtonVariant.Primary) }
                } else {
                    SettingsCard("Branch protection rules", "Who can push to matching branches, and what has to happen before.") {
                        rules.forEach { rule -> row { RuleRow(rule, { open(rule.ruleId) }, { deleting = rule }) } }
                    }
                }
                SettingsCard {
                    row {
                        NavigationRow("Rulesets", SettingsSection.Rules.icon, { navigator.navigate(SettingsSection.Rules.route(repo)) })
                    }
                }
            }
        }
    }
    deleting?.let { rule ->
        ConfirmDialog(
            "Delete branch protection rule",
            "Branches that match ${rule.pattern} will no longer be protected by this rule.",
            "Delete", { model.delete(rule) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
private fun RuleRow(rule: ProtectedBranches, onEdit: () -> Unit, onDelete: () -> Unit) {
    ActionListItem(
        onClick = onEdit,
        trailing = {
            ActionMenu(
                listOf(
                    MenuItem("Edit", Octicons.Pencil16, onClick = onEdit),
                    MenuItem("Delete", Octicons.Trash16, danger = true, onClick = onDelete),
                ),
            ) { open -> KebabButton(open, contentDescription = "Manage the rule for ${rule.pattern}") }
        },
    ) {
        Text(rule.pattern, style = PrimerTheme.typography.codeBlock, maxLines = 1, overflow = TextOverflow.Ellipsis)
        MutedText(
            if (rule.matches == 0) "Not applied to any branches" else "Currently applies to ${plural(rule.matches, "branch", "branches")}",
        )
    }
}
