package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.network.graphql.type.LockReason

/** Asks why a conversation is locked. The reason is optional and visible to everybody. */
@Composable
fun LockSheet(onLock: (LockReason?) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf<LockReason?>(null) }
    BottomSheet(onDismiss, title = "Lock conversation") {
        Text(
            "Only people with write access will be able to comment. The reason is shown in the timeline.",
            Modifier.padding(16.dp),
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
        )
        LOCK_REASONS.forEach { (value, title) -> ActionListItem(title, selected = value == reason, onClick = { reason = value }) }
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Button("Lock this conversation", variant = ButtonVariant.Danger, modifier = Modifier.fillMaxWidth(), onClick = {
                onLock(reason)
                onDismiss()
            })
        }
    }
}
