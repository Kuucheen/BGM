package io.github.kuucheen.bettergithub.feature.reposettings.integrations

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
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class DeployKey(
    val id: Long,
    val title: String,
    val key: String,
    val readOnly: Boolean,
    val createdAt: Instant,
    val lastUsed: Instant? = null,
    val addedBy: String? = null,
)

private const val ADD = "add"

class DeployKeysModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/keys"

    val keys: Pager<DeployKey> = pager(DeployKey::id) { github.getPage(path, it) }

    fun add(title: String, key: String, canWrite: Boolean, onAdded: () -> Unit) {
        action(ADD) {
            val added = github.post<DeployKey>(path, jsonBody("title" to title, "key" to key, "read_only" to !canWrite))
            keys.update { listOf(added) + it }
            onAdded()
        }
    }

    fun delete(key: DeployKey) {
        val before = keys.state.value.items
        keys.update { it - key }
        action("delete:${key.id}", onError = { keys.update { before } }) { github.delete("$path/${key.id}") }
    }
}

@Composable
fun DeployKeysScreen(repo: RepoId, model: DeployKeysModel = koinViewModel { parametersOf(repo) }) {
    val running by model.running.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DeployKey?>(null) }
    SettingsPage(
        "Deploy keys", repo, SettingsSection.DeployKeys.path, model,
        actions = { IconButton(Octicons.Plus16, "Add deploy key", { adding = true }) },
    ) {
        PagedList(
            pager = model.keys,
            key = DeployKey::id,
            empty = {
                Blankslate(
                    "There are no deploy keys for this repository",
                    description = "Deploy keys are SSH keys that give a server access to a single repository.",
                    icon = Octicons.Key24,
                ) { Button("Add deploy key", { adding = true }, variant = ButtonVariant.Primary) }
            },
        ) { key -> KeyRow(key) { deleting = key } }
    }
    if (adding) AddKeyDialog(ADD in running, { title, key, canWrite -> model.add(title, key, canWrite) { adding = false } }) { adding = false }
    deleting?.let { key ->
        ConfirmDialog(
            "Delete ${key.title}",
            "Any applications or scripts using this SSH key will no longer be able to access $repo. This can't be undone.",
            "Delete deploy key", { model.delete(key) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
private fun KeyRow(key: DeployKey, onDelete: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        leading = { Octicon(Octicons.Key16, null, tint = if (key.lastUsed == null) muted else PrimerTheme.colors.foreground.success) },
        trailing = { IconButton(Octicons.Trash16, "Delete ${key.title}", onDelete) },
    ) {
        Text(key.title, style = PrimerTheme.typography.titleSmall)
        Text(key.key, style = PrimerTheme.typography.codeBlock, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        MutedText("Added ${key.createdAt.relativeTime()}" + key.addedBy?.let { " by $it" }.orEmpty())
        val lastUse = key.lastUsed?.let { "Last used ${it.relativeTime()}" } ?: "Never used"
        MutedText("$lastUse · ${if (key.readOnly) "Read-only" else "Read/write"}")
    }
}

@Composable
private fun AddKeyDialog(saving: Boolean, onAdd: (title: String, key: String, canWrite: Boolean) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var canWrite by rememberSaveable { mutableStateOf(false) }
    PrimerDialog(
        title = "Add deploy key",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Add key",
                { onAdd(title.trim(), key.trim(), canWrite) },
                variant = ButtonVariant.Primary,
                enabled = title.isNotBlank() && isPublicKey(key.trim()),
                loading = saving,
            )
        },
    ) {
        FormField("Title", required = true) { TextInput(title, { title = it }) }
        FormField(
            "Key", required = true, error = if (key.isNotBlank() && !isPublicKey(key.trim())) "This is not a public SSH key." else null,
        ) {
            TextInput(
                key, { key = it }, minLines = 4, maxLines = 8, monospace = true,
                placeholder = "Begins with 'ssh-ed25519', 'ecdsa-sha2-nistp256' or 'ssh-rsa'",
            )
        }
        CheckboxRow("Allow write access", canWrite, { canWrite = it }, description = "Can this key be used to push to this repository?")
    }
}

/** Mostly keeps people from pasting their private key. */
internal fun isPublicKey(text: String): Boolean =
    '\n' !in text && text.split(' ').let { it.size >= 2 && (it[0].startsWith("ssh-") || it[0].startsWith(
        "ecdsa-",
    ) || it[0].startsWith("sk-")) }
