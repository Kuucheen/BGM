package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.titleText

private const val COLLAPSED_SIZE = 5

@Composable
fun AttentionBox(state: LoadState<List<AttentionItem>>, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    BorderBox(modifier) {
        when (state) {
            LoadState.Loading -> SkeletonList(rows = 3, avatar = false)
            is LoadState.Failed -> Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(state.error.message, Modifier.weight(1f), color = PrimerTheme.colors.foreground.muted)
                Button("Try again", onRetry)
            }
            is LoadState.Loaded -> if (state.value.isEmpty()) NothingToDo() else AttentionList(state.value)
        }
    }
}

@Composable
private fun NothingToDo() {
    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Octicon(Octicons.CheckCircle16, null, tint = PrimerTheme.colors.foreground.success)
        Text("You're all caught up", color = PrimerTheme.colors.foreground.muted)
    }
}

@Composable
private fun AttentionList(items: List<AttentionItem>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visible = if (expanded || items.size <= COLLAPSED_SIZE + 1) items else items.take(COLLAPSED_SIZE)
    visible.forEachIndexed { index, item ->
        if (index > 0) Divider()
        AttentionRow(item)
    }
    if (items.size > COLLAPSED_SIZE + 1) {
        Divider()
        ShowMoreRow(if (expanded) "Show less" else "Show ${items.size - COLLAPSED_SIZE} more", expanded) { expanded = !expanded }
    }
}

@Composable
fun ShowMoreRow(text: String, expanded: Boolean, onClick: () -> Unit) {
    ActionListItem(onClick = onClick) {
        Row(Modifier.align(Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text(text, style = PrimerTheme.typography.button, color = PrimerTheme.colors.foreground.link)
            Octicon(if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16, null, tint = PrimerTheme.colors.foreground.link)
        }
    }
}

@Composable
private fun AttentionRow(item: AttentionItem) {
    val navigator = LocalNavigator.current
    val typography = PrimerTheme.typography
    val muted = PrimerTheme.colors.foreground.muted
    val (icon, color) = item.reason.style()
    ActionListItem(
        onClick = { navigator.navigate(item.route) },
        leading = { StateIcon(item.state, Modifier.padding(top = 2.dp)) },
        verticalAlignment = Alignment.Top,
    ) {
        Text("${item.repo} #${item.number}", style = typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(titleText(item.title), style = typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
            Octicon(icon, null, tint = color, size = 14.dp)
            Text(item.reason.title, style = typography.caption, color = color, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                listOfNotNull(item.author?.let { "by $it" }, "updated ${item.updatedAt.relativeTime()}").joinToString(" · ", prefix = "· "),
                style = typography.caption,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AttentionReason.style(): Pair<ImageVector, Color> = with(PrimerTheme.colors.foreground) {
    when (this@style) {
        AttentionReason.ReviewRequested -> Octicons.Eye16 to attention
        AttentionReason.ChangesRequested -> Octicons.FileDiff16 to danger
        AttentionReason.ChecksFailing -> Octicons.XCircleFill16 to danger
        AttentionReason.Conflicts -> Octicons.Alert16 to attention
        AttentionReason.ReadyToMerge -> Octicons.GitMerge16 to success
        AttentionReason.Assigned -> Octicons.Person16 to accent
    }
}
