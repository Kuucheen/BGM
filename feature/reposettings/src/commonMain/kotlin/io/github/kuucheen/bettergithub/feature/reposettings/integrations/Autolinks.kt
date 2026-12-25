package io.github.kuucheen.bettergithub.feature.reposettings.integrations

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class Autolink(val id: Long = 0, val keyPrefix: String, val urlTemplate: String, val isAlphanumeric: Boolean = true) {
    val isValid: Boolean get() = keyPrefix.isNotBlank() && NUMBER in urlTemplate && urlTemplate.startsWith("http")

    companion object {
        /** Stands for the reference in the address. */
        const val NUMBER = "<num>"
    }
}

private const val ADDING = "adding"

class AutolinksModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/autolinks"

    val autolinks: Loader<List<Autolink>> = freshLoader { github.get(path) }

    fun add(autolink: Autolink, onAdded: () -> Unit) {
        action(ADDING) {
            val body = jsonBody(
                "key_prefix" to autolink.keyPrefix, "url_template" to autolink.urlTemplate, "is_alphanumeric" to autolink.isAlphanumeric,
            )
            val added = github.post<Autolink>(path, body)
            autolinks.update { it + added }
            onAdded()
        }
    }

    fun delete(autolink: Autolink) {
        val before = autolinks.state.value.valueOrNull ?: return
        autolinks.change("delete:${autolink.id}", before, before - autolink, { it }) { github.delete("$path/${autolink.id}") }
    }
}

@Composable
fun AutolinksScreen(repo: RepoId, model: AutolinksModel = koinViewModel { parametersOf(repo) }) {
    val running by model.running.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Autolink?>(null) }
    SettingsPage(
        "Autolink references", repo, SettingsSection.Autolinks.path, model,
        actions = { IconButton(Octicons.Plus16, "Add autolink reference", { adding = true }) },
    ) {
        LoadContent(model.autolinks, placeholder = { CardsPlaceholder() }) { autolinks ->
            SettingsColumn {
                if (autolinks.isEmpty()) {
                    Blankslate(
                        "No autolink references yet",
                        description = "Autolink references link to an external resource like a JIRA issue or Zendesk ticket when " +
                            "somebody mentions it.",
                        icon = Octicons.CrossReference24,
                    ) { Button("Add autolink reference", { adding = true }, variant = ButtonVariant.Primary) }
                } else {
                    SettingsCard("Autolink references", "Mentions that start with these prefixes link to an external resource.") {
                        autolinks.forEach { autolink ->
                            row {
                                ActionListItem(
                                    trailing = { IconButton(Octicons.Trash16, "Delete ${autolink.keyPrefix}", { deleting = autolink }) },
                                ) {
                                    Text("${autolink.keyPrefix}${Autolink.NUMBER}", style = PrimerTheme.typography.codeBlock)
                                    MutedText(autolink.urlTemplate)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) AddAutolinkDialog(ADDING in running, { model.add(it) { adding = false } }) { adding = false }
    deleting?.let { autolink ->
        ConfirmDialog(
            "Delete autolink reference", "${autolink.keyPrefix}${Autolink.NUMBER} will no longer be turned into links.", "Delete",
            { model.delete(autolink) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
private fun AddAutolinkDialog(saving: Boolean, onAdd: (Autolink) -> Unit, onDismiss: () -> Unit) {
    var prefix by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var alphanumeric by rememberSaveable { mutableStateOf(true) }
    val autolink = Autolink(keyPrefix = prefix.trim(), urlTemplate = url.trim(), isAlphanumeric = alphanumeric)
    PrimerDialog(
        title = "Add autolink reference",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Add",
                { onAdd(autolink) },
                variant = ButtonVariant.Primary, enabled = autolink.isValid, loading = saving,
            )
        },
    ) {
        FormField("Reference prefix", required = true) { TextInput(prefix, { prefix = it }, placeholder = "TICKET-") }
        FormField("Target URL", required = true, hint = "Must contain ${Autolink.NUMBER} for the reference number.") {
            TextInput(url, { url = it }, placeholder = "https://example.com/TICKET?query=${Autolink.NUMBER}")
        }
        SwitchRow(
            "Alphanumeric", alphanumeric, { alphanumeric = it },
            description = "References can contain letters and dashes as well as numbers.",
        )
    }
}
