package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator

@Composable
internal fun DetailsView(details: Block.Details) {
    val markup = LocalMarkup.current
    var isOpen by rememberSaveable { mutableStateOf(details.isOpen) }
    Column(Modifier.fillMaxWidth()) {
        // Without this, taps would be taken for selecting the text.
        DisableSelection {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) { isOpen = !isOpen }
                    .semantics { stateDescription = if (isOpen) "Expanded" else "Collapsed" }
                    .heightIn(min = 36.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val arrow = if (isOpen) Octicons.TriangleDown16 else Octicons.TriangleRight16
                Octicon(arrow, null, Modifier.width(20.dp), tint = markup.text.color)
                Blocks(details.summary, Modifier.weight(1f))
            }
        }
        if (isOpen && details.blocks.isNotEmpty()) Blocks(details.blocks, Modifier.padding(top = markup.gap(8)))
    }
}

/** The history below an answer sent by email, behind the same `…` button as on github.com. */
@Composable
internal fun QuotedEmailView(email: Block.QuotedEmail) {
    val colors = PrimerTheme.colors
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = if (isOpen) "Hide quoted text" else "Show quoted text") { isOpen = !isOpen }
                .padding(horizontal = 4.dp, vertical = 12.dp),
        ) {
            Octicon(Octicons.Ellipsis16, "Quoted text", tint = colors.foreground.muted, size = 20.dp)
        }
        if (isOpen) WithText({ it.copy(color = colors.foreground.muted) }) { Blocks(email.blocks) }
    }
}

/** Videos play in the browser. */
@Composable
internal fun VideoView(video: Block.Video) {
    val colors = PrimerTheme.colors
    val navigator = LocalNavigator.current
    val shape = RoundedCornerShape(6.dp)
    DisableSelection {
        Row(
            Modifier.fillMaxWidth().clip(shape).border(1.dp, colors.border.default, shape)
                .clickable(onClickLabel = "Play in browser") { navigator.openInBrowser(video.url) }
                .padding(12.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Octicon(Octicons.Play24, null, tint = colors.foreground.muted, size = 24.dp)
            Column(Modifier.weight(1f)) {
                Text(video.name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text("Play video in browser", style = PrimerTheme.typography.bodySmall, color = colors.foreground.muted)
            }
            Octicon(Octicons.LinkExternal16, null, tint = colors.foreground.muted)
        }
    }
}
