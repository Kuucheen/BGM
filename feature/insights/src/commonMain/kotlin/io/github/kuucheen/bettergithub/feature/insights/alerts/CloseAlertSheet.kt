package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import androidx.compose.material3.Text

/** GitHub cuts off or refuses longer comments. */
private const val MAX_COMMENT = 280

/** Asks why an alert should be closed. */
@Composable
internal fun CloseAlertSheet(kind: AlertKind, onClose: (ClosingReason, comment: String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf<ClosingReason?>(null) }
    var comment by rememberSaveable { mutableStateOf("") }
    BottomSheet(onDismiss, title = kind.closeTitle) {
        kind.reasons.forEach { option ->
            ActionListItem(onClick = { reason = option }, leading = { RadioButton(option == reason, null) }) {
                Text(option.title)
                Text(option.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            }
        }
        Column(Modifier.padding(16.dp)) {
            FormField("Comment", hint = "Optional, up to $MAX_COMMENT characters") {
                TextInput(comment, { comment = it.take(MAX_COMMENT) }, minLines = 2, maxLines = 5)
            }
            Button(
                kind.closeTitle,
                {
                    reason?.let { onClose(it, comment) }
                    onDismiss()
                },
                Modifier.fillMaxWidth().padding(top = 16.dp),
                variant = ButtonVariant.Primary,
                enabled = reason != null,
            )
        }
    }
}
