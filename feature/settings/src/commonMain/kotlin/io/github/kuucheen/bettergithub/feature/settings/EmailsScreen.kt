package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun EmailsScreen(model: EmailsModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<EmailAddress?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Emails", onBack = navigator::back) { IconButton(Octicons.Plus24, "Add email address", { adding = true }) }
        LoadContent(model.emails, Modifier.weight(1f)) { emails ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                emails.sortedByDescending { it.primary }.forEach { address ->
                    EmailRow(address, onDelete = { deleting = address }.takeUnless { address.primary })
                    Divider()
                }
                emails.firstOrNull { it.primary }?.let { PrivacySwitch(it, model) }
                Divider()
                navigator.webUrl(Route.Emails)?.let {
                    WebRow("More email settings", Octicons.Mail16, it, "Change the primary and backup address, or resend a confirmation.")
                }
            }
        }
    }
    if (adding) {
        val running by model.running.collectAsStateWithLifecycle()
        AddEmailDialog(busy = EmailsModel.ADD in running, onAdd = { model.add(it) { adding = false } }, onDismiss = { adding = false })
    }
    deleting?.let { address ->
        ConfirmDialog(
            title = "Delete email address?",
            text = "${address.email} is removed from your account. Commits made with it are no longer linked to you.",
            confirmText = "Delete",
            onConfirm = { model.delete(address) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun EmailRow(address: EmailAddress, onDelete: (() -> Unit)?) {
    ActionListItem(
        leading = { Octicon(Octicons.Mail16, null, tint = PrimerTheme.colors.foreground.muted, size = 18.dp) },
        trailing = onDelete?.let { { IconButton(Octicons.Trash16, "Delete ${address.email}", it, iconSize = 16.dp) } },
    ) {
        Text(address.email, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(4.dp)) {
            if (address.primary) Label("Primary", variant = LabelVariant.Success)
            if (address.verified) Label("Verified", variant = LabelVariant.Muted) else Label("Unverified", variant = LabelVariant.Attention)
            when (address.visibility) {
                "public" -> Label("Public", variant = LabelVariant.Muted)
                "private" -> Label("Private", variant = LabelVariant.Muted)
            }
        }
    }
}

@Composable
private fun PrivacySwitch(primary: EmailAddress, model: EmailsModel) {
    SwitchRow(
        text = "Keep my email address private",
        checked = primary.visibility != "public",
        onCheckedChange = model::setPrivate,
        description = "GitHub removes it from your profile and uses a noreply address for edits and merges on the website.",
    )
}

@Composable
private fun AddEmailDialog(busy: Boolean, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    val submit = { if (isEmailAddress(address)) onAdd(address) }
    PrimerDialog(
        title = "Add email address",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button("Add", submit, variant = ButtonVariant.Primary, enabled = isEmailAddress(address), loading = busy)
        },
    ) {
        FormField("Email address", hint = "GitHub sends a confirmation link to it.") {
            TextInput(address, { address = it }, placeholder = "you@example.com", keyboardType = KeyboardType.Email, onSubmit = submit)
        }
    }
}
