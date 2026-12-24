package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlin.time.Clock
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun KeysScreen(model: KeysModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val draft by model.draft.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<PublicKey?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("SSH and GPG keys", onBack = navigator::back) {
            IconButton(Octicons.Plus24, "New key", { model.edit(KeyDraft(KeyKind.Authentication)) })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            KeyKind.entries.forEach { kind ->
                KeySection(kind, model, onDelete = { deleting = it })
                Divider()
            }
        }
    }
    draft?.let { KeySheet(it, model) }
    deleting?.let { key ->
        ConfirmDialog(
            title = "Delete “${key.title}”?",
            text = when (key.kind) {
                KeyKind.Authentication -> "Computers and scripts that use this key lose access to your repositories. This can't be undone."
                else -> "Commits and tags signed with this key will no longer be shown as verified. This can't be undone."
            },
            confirmText = "Delete",
            onConfirm = { model.delete(key) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun KeySection(kind: KeyKind, model: KeysModel, onDelete: (PublicKey) -> Unit) {
    val loader = model.keysOf(kind)
    val state by loader.state.collectAsStateWithLifecycle()
    val muted = PrimerTheme.colors.foreground.muted
    SectionHeader("${kind.title}s", count = state.valueOrNull?.size?.takeIf { it > 0 })
    when (val current = state) {
        LoadState.Loading -> SkeletonList(rows = 1, avatar = false)
        is LoadState.Failed -> Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Text(current.error.message, color = muted)
            LinkText("Try again", loader::refresh)
        }
        is LoadState.Loaded -> {
            if (current.value.isEmpty()) Text("No keys of this kind.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), color = muted)
            current.value.forEach { KeyRow(it, onDelete) }
        }
    }
}

@Composable
private fun KeyRow(key: PublicKey, onDelete: (PublicKey) -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        leading = { Octicon(Octicons.Key16, null, tint = muted, size = 18.dp) },
        trailing = { IconButton(Octicons.Trash16, "Delete ${key.title}", { onDelete(key) }, iconSize = 16.dp) },
    ) {
        Text(key.title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        key.fingerprint?.let { Text(it, style = PrimerTheme.typography.codeInline, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (key.emails.isNotEmpty()) Text(key.emails.joinToString(), style = PrimerTheme.typography.bodySmall, color = muted)
        Text(key.history(), style = PrimerTheme.typography.bodySmall, color = muted)
        if (key.readOnly || key.revoked || key.isExpired) {
            FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp)) {
                if (key.readOnly) Label("Read-only", variant = LabelVariant.Muted)
                if (key.revoked) Label("Revoked", variant = LabelVariant.Danger)
                if (key.isExpired) Label("Expired", variant = LabelVariant.Danger)
            }
        }
    }
}

private val PublicKey.isExpired: Boolean get() = expiresAt != null && expiresAt < Clock.System.now()

private fun PublicKey.history(): String = listOfNotNull(
    createdAt?.let { "Added on ${it.formatDate(alwaysShowYear = true)}" },
    if (kind == KeyKind.Authentication) lastUsed?.let { "last used ${it.relativeTime()}" } ?: "never used" else null,
    expiresAt?.takeIf { !isExpired }?.let { "expires on ${it.formatDate(alwaysShowYear = true)}" },
).joinToString(" · ")

@Composable
private fun KeySheet(draft: KeyDraft, model: KeysModel) {
    val gpg = draft.kind == KeyKind.Gpg
    BottomSheet(onDismiss = { model.edit(null) }, title = "Add new key") {
        KeyKind.entries.forEach { kind ->
            ActionListItem(
                onClick = { model.edit(draft.copy(kind = kind, error = null)) },
                leading = { RadioButton(draft.kind == kind, onClick = null) },
            ) {
                Text(kind.title)
                Text(kind.purpose, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            }
        }
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Title", hint = "Left empty, the key's own comment is used.".takeIf { !gpg }) {
                TextInput(draft.title, { model.edit(draft.copy(title = it)) }, placeholder = "Work laptop")
            }
            FormField("Key", required = true, error = draft.error) {
                TextInput(
                    draft.key,
                    { model.edit(draft.copy(key = it, error = null)) },
                    placeholder = if (gpg) "-----BEGIN PGP PUBLIC KEY BLOCK-----" else "ssh-ed25519 AAAA…",
                    isError = draft.error != null,
                    minLines = 5,
                    maxLines = 10,
                    monospace = true,
                )
            }
            Button(
                "Add key",
                model::add,
                Modifier.fillMaxWidth(),
                ButtonVariant.Primary,
                ButtonSize.Large,
                enabled = draft.key.isNotBlank(),
                loading = draft.busy,
            )
        }
    }
}
