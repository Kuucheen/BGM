package io.github.kuucheen.bettergithub.feature.notifications.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** Says what just happened and offers to take it back. */
@Composable
internal fun UndoBar(step: TriageStep, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(PrimerShape).background(colors.background.emphasis).padding(start = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Text(step.message, Modifier.weight(1f).padding(vertical = 8.dp), color = colors.foreground.onEmphasis)
        Row(
            Modifier.clickable(role = Role.Button, onClick = onUndo).heightIn(min = 48.dp).padding(horizontal = 16.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Octicon(Octicons.Undo16, null, tint = colors.foreground.onEmphasis)
            Text("Undo", color = colors.foreground.onEmphasis, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** What can be done with the selected notifications, in reach of the thumb. */
@Composable
internal fun SelectionBar(view: InboxView, allSaved: Boolean, onAction: (TriageAction) -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Column(modifier.fillMaxWidth().background(colors.component.headerBg)) {
        Divider(color = colors.border.default)
        Row(Modifier.height(60.dp)) {
            if (view == InboxView.Inbox) {
                BarButton("Done", Octicons.Check16) { onAction(TriageAction.Done) }
                BarButton("Read", Octicons.Read16) { onAction(TriageAction.Read) }
            }
            BarButton(if (allSaved) "Unsave" else "Save", if (allSaved) Octicons.BookmarkSlash16 else Octicons.Bookmark16, onSave)
            if (view == InboxView.Inbox) {
                BarButton("Unsubscribe", Octicons.BellSlash16) { onAction(TriageAction.Unsubscribe) }
                BarButton("Ignore", Octicons.EyeClosed16) { onAction(TriageAction.Ignore) }
            }
        }
    }
}

@Composable
private fun RowScope.BarButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Octicon(icon, null, tint = PrimerTheme.colors.foreground.default, size = 18.dp)
            Text(text, style = PrimerTheme.typography.caption, maxLines = 1)
        }
    }
}
