package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReactionContent

/** The eight reactions in GitHub's order. [rest] is the name used by the REST API. */
enum class Reaction(val emoji: String, val content: ReactionContent, val rest: String) {
    ThumbsUp("👍", ReactionContent.THUMBS_UP, "+1"),
    ThumbsDown("👎", ReactionContent.THUMBS_DOWN, "-1"),
    Laugh("😄", ReactionContent.LAUGH, "laugh"),
    Hooray("🎉", ReactionContent.HOORAY, "hooray"),
    Confused("😕", ReactionContent.CONFUSED, "confused"),
    Heart("❤️", ReactionContent.HEART, "heart"),
    Rocket("🚀", ReactionContent.ROCKET, "rocket"),
    Eyes("👀", ReactionContent.EYES, "eyes"),
    ;

    companion object {
        fun of(content: ReactionContent): Reaction? = entries.firstOrNull { it.content == content }
    }
}

@Immutable
data class ReactionCount(val reaction: Reaction, val count: Int, val viewerHasReacted: Boolean)

/** The state after the user added or removed [reaction]. */
fun List<ReactionCount>.toggled(reaction: Reaction): List<ReactionCount> {
    val current = firstOrNull { it.reaction == reaction } ?: ReactionCount(reaction, 0, false)
    val change = if (current.viewerHasReacted) -1 else 1
    val changed = ReactionCount(reaction, current.count + change, !current.viewerHasReacted)
    return (filter { it.reaction != reaction } + changed).filter { it.count > 0 }.sortedBy { it.reaction }
}

/** All reactions with their counts and a button to add another. A null [onToggle] makes it read-only. */
@Composable
fun ReactionBar(reactions: List<ReactionCount>, onToggle: ((Reaction) -> Unit)?, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val visible = reactions.filter { it.count > 0 }
    if (visible.isEmpty() && onToggle == null) return
    FlowRow(modifier, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
        if (onToggle != null) ReactionPicker(reactions, onToggle)
        visible.forEach { item ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (item.viewerHasReacted) colors.component.reactionSelectedBg else colors.background.default)
                    .border(1.dp, if (item.viewerHasReacted) colors.border.accentEmphasis else colors.border.default, CircleShape)
                    .clickable(enabled = onToggle != null) { onToggle?.invoke(item.reaction) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.reaction.emoji, style = PrimerTheme.typography.caption)
                Text(
                    formatCount(item.count),
                    style = PrimerTheme.typography.caption,
                    color = if (item.viewerHasReacted) colors.component.reactionSelectedFg else colors.foreground.muted,
                )
            }
        }
    }
}

@Composable
private fun ReactionPicker(reactions: List<ReactionCount>, onToggle: (Reaction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = PrimerTheme.colors
    Box {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.background.muted)
                .border(1.dp, colors.border.default, CircleShape)
                .clickable { expanded = true }
                .semantics { contentDescription = "Add reaction" }
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) { Octicon(Octicons.Smiley16, null, tint = colors.foreground.muted) }
        DropdownMenu(expanded, { expanded = false }, containerColor = colors.component.overlayBg) {
            FlowRow(Modifier.padding(horizontal = 8.dp)) {
                Reaction.entries.forEach { reaction ->
                    val selected = reactions.any { it.reaction == reaction && it.viewerHasReacted }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (selected) colors.component.reactionSelectedBg else colors.component.overlayBg)
                            .clickable {
                                expanded = false
                                onToggle(reaction)
                            },
                        Alignment.Center,
                    ) { Text(reaction.emoji, fontSize = 20.sp) }
                }
            }
        }
    }
}
