package io.github.kuucheen.bettergithub.feature.copilot.spaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TextInput

@Composable
internal fun AddLinkDialog(model: SpaceModel, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val link = parseResource(text)
    SpaceDialog("Add a source", "Add", SpaceModel.ADD, link != null, model, { link?.let { model.addLink(it, onDismiss) } }, onDismiss) {
        FormField(
            "Link",
            hint = "To a repository, file, issue or pull request on GitHub.",
            error = "This isn't a link to one of these.".takeIf { text.isNotBlank() && link == null },
        ) { TextInput(text, { text = it }, placeholder = "https://github.com/…") }
    }
}

@Composable
internal fun AddNoteDialog(model: SpaceModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    SpaceDialog("Add a note", "Add", SpaceModel.ADD, text.isNotBlank(), model, { model.addNote(name, text, onDismiss) }, onDismiss) {
        FormField("Name") { TextInput(name, { name = it }, placeholder = "Note") }
        FormField("Text", required = true) { TextInput(text, { text = it }, placeholder = "What Copilot should know", minLines = 5, maxLines = 10) }
    }
}

@Composable
internal fun InviteDialog(model: SpaceModel, onDismiss: () -> Unit) {
    val roles = remember { listOf(SpaceRole.Reader, SpaceRole.Writer, SpaceRole.Admin) }
    var login by remember { mutableStateOf("") }
    var role by remember { mutableIntStateOf(0) }
    SpaceDialog("Invite somebody", "Invite", SpaceModel.INVITE, login.isNotBlank(), model, { model.invite(login, roles[role], onDismiss) }, onDismiss) {
        FormField("Username", required = true) { TextInput(login, { login = it }, placeholder = "octocat") }
        FormField("Role") { SegmentedControl(roles.map { it.title }, role, { role = it }) }
    }
}

@Composable
private fun SpaceDialog(
    title: String,
    confirmText: String,
    actionKey: String,
    canConfirm: Boolean,
    model: SpaceModel,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    fields: @Composable () -> Unit,
) {
    val running by model.running.collectAsStateWithLifecycle()
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(confirmText, onConfirm, variant = ButtonVariant.Primary, enabled = canConfirm, loading = actionKey in running)
        },
    ) { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { fields() } }
}
