package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** GitHub's arrow with the number of upvotes. */
@Composable
internal fun UpvoteButton(upvotes: Upvotes, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val content = if (upvotes.hasUpvoted) colors.foreground.accent else colors.foreground.muted
    Row(
        modifier.minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(if (upvotes.hasUpvoted) colors.background.accentMuted else colors.background.default)
            .border(1.dp, if (upvotes.hasUpvoted) colors.border.accentEmphasis else colors.border.default, CircleShape)
            .toggleable(upvotes.hasUpvoted, enabled = upvotes.canUpvote, role = Role.Checkbox) { onToggle() }
            .heightIn(min = 30.dp)
            .padding(horizontal = 10.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.ArrowUp16, "Upvotes", tint = content)
        Text(formatCount(upvotes.count), style = PrimerTheme.typography.button, color = content)
    }
}
