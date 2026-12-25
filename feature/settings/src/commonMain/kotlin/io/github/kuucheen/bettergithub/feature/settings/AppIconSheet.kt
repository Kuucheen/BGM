package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.AppMark
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon

private const val ICONS_PER_ROW = 4

@Composable
internal fun AppIconSheet(settings: AppSettings, onDismiss: () -> Unit) {
    val name by settings.appIcon.flow.collectAsStateWithLifecycle()
    val chosen = AppIcon.named(name)
    BottomSheet(onDismiss, title = "App icon") {
        Column(Modifier.selectableGroup().padding(horizontal = 12.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
            AppIcon.entries.chunked(ICONS_PER_ROW).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                    row.forEach { icon -> AppIconOption(icon, icon == chosen, { settings.appIcon.value = icon.name }, Modifier.weight(1f)) }
                }
            }
        }
        Text(
            "You'll see the new color on your home screen once you leave the app, unless your device gives all icons its own colors.",
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

@Composable
private fun AppIconOption(icon: AppIcon, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val border = if (selected) PrimerTheme.colors.border.accentEmphasis else Color.Transparent
    Column(
        modifier.clip(PrimerShape).selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 8.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        AppMark(icon, Modifier.border(2.dp, border, RoundedCornerShape(19.dp)).padding(4.dp), size = 60.dp)
        Text(
            icon.name,
            style = PrimerTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            maxLines = 1,
        )
    }
}
