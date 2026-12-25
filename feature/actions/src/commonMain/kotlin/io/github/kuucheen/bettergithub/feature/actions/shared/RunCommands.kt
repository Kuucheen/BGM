package io.github.kuucheen.bettergithub.feature.actions.shared

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand

val RunCommand.icon: ImageVector
    get() = when (this) {
        RunCommand.Approve -> Octicons.Check16
        RunCommand.RerunAll, RunCommand.RerunFailed -> Octicons.Sync16
        RunCommand.Cancel -> Octicons.Stop16
        RunCommand.ForceCancel -> Octicons.NoEntry16
        RunCommand.DeleteLogs, RunCommand.Delete -> Octicons.Trash16
    }

/** Asks before doing [command]. Jobs can be repeated with more detailed logs. */
@Composable
fun RunCommandDialog(command: RunCommand, onConfirm: (debug: Boolean) -> Unit, onDismiss: () -> Unit) {
    if (command.isRerun) {
        RerunDialog(command.title, command.question, onConfirm, onDismiss)
    } else {
        ConfirmDialog(
            title = "${command.title}?",
            text = command.question,
            confirmText = command.title,
            onConfirm = { onConfirm(false) },
            onDismiss = onDismiss,
            danger = command.isDestructive,
        )
    }
}

@Composable
fun RerunDialog(title: String, text: String, onConfirm: (debug: Boolean) -> Unit, onDismiss: () -> Unit) {
    var debug by remember { mutableStateOf(false) }
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Re-run jobs",
                {
                    onDismiss()
                    onConfirm(debug)
                },
                variant = ButtonVariant.Primary,
            )
        },
    ) {
        Text(text)
        CheckboxRow("Enable debug logging", debug, { debug = it }, description = "Runner and step debug messages appear in the logs")
    }
}
