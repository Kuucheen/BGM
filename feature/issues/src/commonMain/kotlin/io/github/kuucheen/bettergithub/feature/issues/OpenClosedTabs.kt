package io.github.kuucheen.bettergithub.feature.issues

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** GitHub's `941 Open  5,766 Closed` above lists. [isOpen] is null when the list shows both. */
@Composable
internal fun OpenClosedTabs(
    isOpen: Boolean?,
    openCount: Int?,
    closedCount: Int?,
    onSelect: (open: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    openIcon: ImageVector = Octicons.IssueOpened16,
) {
    Row(modifier) {
        StateTab("Open", openCount, openIcon, isOpen == true) { onSelect(true) }
        StateTab("Closed", closedCount, Octicons.Check16, isOpen == false) { onSelect(false) }
    }
}

@Composable
private fun StateTab(title: String, count: Int?, icon: ImageVector, isSelected: Boolean, onClick: () -> Unit) {
    val color = if (isSelected) PrimerTheme.colors.foreground.default else PrimerTheme.colors.foreground.muted
    Row(
        modifier = Modifier
            .clip(PrimerShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = isSelected }
            .heightIn(min = 44.dp)
            .padding(end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Octicon(icon, null, tint = color)
        Text(
            listOfNotNull(count?.let(::formatNumber), title).joinToString(" "),
            style = PrimerTheme.typography.button,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            maxLines = 1,
        )
    }
}
