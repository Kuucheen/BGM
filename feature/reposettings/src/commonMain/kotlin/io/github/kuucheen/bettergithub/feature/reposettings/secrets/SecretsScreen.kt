package io.github.kuucheen.bettergithub.feature.reposettings.secrets

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class SecretsTab(val title: String, val store: SecretStore, val webPath: String) {
    Secrets("Secrets", SecretStore.ActionsSecrets, "secrets/actions"),
    Variables("Variables", SecretStore.ActionsVariables, "variables/actions"),
    Dependabot("Dependabot", SecretStore.Dependabot, "secrets/dependabot"),
    Codespaces("Codespaces", SecretStore.Codespaces, "secrets/codespaces"),
    Agents("Agent secrets", SecretStore.AgentsSecrets, "secrets/agents"),
    AgentVariables("Agent variables", SecretStore.AgentsVariables, "variables/agents"),
}

@Composable
fun SecretsScreen(repo: RepoId) {
    var tab by rememberSaveable { mutableStateOf(SecretsTab.Secrets) }
    SecretStorePage(repo, tab.store, SettingsSection.Secrets.title, tab.webPath) {
        UnderlineNav(SecretsTab.entries.map { NavTab(it.title) }, tab.ordinal, { tab = SecretsTab.entries[it] })
        Divider(color = PrimerTheme.colors.border.default)
    }
}

@Composable
fun EnvironmentSecretsScreen(repo: RepoId, environment: String, variables: Boolean) = SecretStorePage(
    repo, SecretStore.ofEnvironment(environment, variables), if (variables) "Environment variables" else "Environment secrets",
    SettingsSection.Environments.path,
)

private sealed interface SecretDialog {
    data object Create : SecretDialog

    data class Change(val entry: SecretEntry) : SecretDialog

    data class Delete(val entry: SecretEntry) : SecretDialog
}

@Composable
private fun SecretStorePage(
    repo: RepoId, store: SecretStore, title: String, webPath: String, tabs: @Composable ColumnScope.() -> Unit = {},
) {
    val model: SecretsModel = koinViewModel(key = store.path) { parametersOf(repo, store) }
    val inherited by model.inherited.state.collectAsStateWithLifecycle()
    var dialog by remember(store) { mutableStateOf<SecretDialog?>(null) }
    val thing = if (store.holdsVariables) "variable" else "secret"
    SettingsPage(title, repo, webPath, model, actions = { IconButton(Octicons.Plus16, "New $thing", { dialog = SecretDialog.Create }) }) {
        tabs()
        PagedList(
            pager = model.entries,
            key = SecretEntry::name,
            header = { inheritedItems(inherited.valueOrNull.orEmpty(), thing) },
            empty = {
                Blankslate(
                    "There are no ${thing}s for ${store.purpose}",
                    description = if (store.holdsVariables) "Variables are shown as plain text and are used for non-sensitive data." else {
                        "Secrets are encrypted before they leave this device and are used for sensitive data."
                    },
                    icon = if (store.holdsVariables) Octicons.Note24 else Octicons.KeyAsterisk24,
                ) { Button("New $thing", { dialog = SecretDialog.Create }, variant = ButtonVariant.Primary) }
            },
        ) { entry -> SecretRow(entry, thing, { dialog = SecretDialog.Change(entry) }, { dialog = SecretDialog.Delete(entry) }) }
    }
    val close = { dialog = null }
    when (val current = dialog) {
        null -> Unit
        SecretDialog.Create -> EntryDialog("New $thing", thing, null, close) { name, value ->
            if (store.holdsVariables) model.createVariable(name, value) else model.saveSecret(name, value)
        }
        is SecretDialog.Change -> EntryDialog("Update $thing", thing, current.entry, close) { name, value ->
            if (store.holdsVariables) model.changeVariable(current.entry, name, value) else model.saveSecret(name, value)
        }
        is SecretDialog.Delete -> ConfirmDialog(
            "Delete ${current.entry.name}", "Workflows and others that use this $thing may fail. This can't be undone.", "Delete $thing",
            { model.delete(current.entry) }, close, danger = true,
        )
    }
}

private fun LazyListScope.inheritedItems(entries: List<SecretEntry>, thing: String) {
    if (entries.isEmpty()) return
    item(key = "inherited") {
        SectionHeader("Organization ${thing}s", count = entries.size)
        Divider()
    }
    items(entries.size, key = { "inherited:${entries[it].name}" }) { index ->
        EntryRow(entries[index], menu = null)
        Divider()
    }
    item(key = "own") {
        SectionHeader("Repository ${thing}s")
        Divider()
    }
}

@Composable
private fun SecretRow(entry: SecretEntry, thing: String, onChange: () -> Unit, onDelete: () -> Unit) = EntryRow(entry, onChange) {
    ActionMenu(
        listOf(
            MenuItem("Update $thing", Octicons.Pencil16, onClick = onChange),
            MenuItem("Delete $thing", Octicons.Trash16, danger = true, onClick = onDelete),
        ),
    ) { open -> KebabButton(open, contentDescription = "Manage ${entry.name}") }
}

@Composable
private fun EntryRow(entry: SecretEntry, onClick: (() -> Unit)? = null, menu: (@Composable () -> Unit)?) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(if (entry.value == null) Octicons.Lock16 else Octicons.Note16, null, tint = muted) },
        trailing = menu,
    ) {
        Text(entry.name, style = PrimerTheme.typography.codeBlock, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (entry.value != null) {
            Text(entry.value, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        MutedText("Updated ${entry.updatedAt.relativeTime()}")
    }
}

/** The [entry] to change, or null for a new one. */
@Composable
private fun EntryDialog(
    title: String, thing: String, entry: SecretEntry?, onDismiss: () -> Unit, onSave: (name: String, value: String) -> Unit,
) {
    val isSecret = thing == "secret"
    var name by rememberSaveable { mutableStateOf(entry?.name.orEmpty()) }
    // Not saveable, because Android writes saved state to disk and secrets must not end up there.
    var value by remember { mutableStateOf(entry?.value.orEmpty()) }
    val problem = nameProblem(name)
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                if (entry == null) "Add $thing" else "Update $thing",
                {
                    onDismiss()
                    onSave(name, value)
                },
                variant = ButtonVariant.Primary,
                enabled = name.isNotEmpty() && problem == null && value.isNotEmpty(),
            )
        },
    ) {
        FormField("Name", required = true, error = problem) {
            // A secret can't be renamed, only stored again under another name.
            TextInput(name, { name = it.uppercase() }, enabled = entry == null || !isSecret, monospace = true)
        }
        FormField(
            if (isSecret) "Secret" else "Value", required = true,
            hint = if (entry != null && isSecret) "The current value can't be shown." else null,
        ) {
            TextInput(value, { value = it }, minLines = 3, maxLines = 8, monospace = true)
        }
    }
}
