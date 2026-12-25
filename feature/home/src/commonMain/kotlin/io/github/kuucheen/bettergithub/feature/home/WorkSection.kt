package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.titleText

/** The entries of "My work" in two columns, so that all of them fit on the first screen. */
@Composable
fun WorkGrid(items: List<WorkItem>, counts: Map<WorkItem, Int>, login: String, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    BorderBox(modifier) {
        items.chunked(2).forEachIndexed { index, row ->
            if (index > 0) Divider()
            Row(Modifier.height(IntrinsicSize.Min)) {
                row.forEachIndexed { column, item ->
                    if (column > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(PrimerTheme.colors.border.muted))
                    WorkCell(item, counts[item], Modifier.weight(1f)) { navigator.navigate(item.route(login)) }
                }
                if (row.size == 1 && items.size > 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WorkCell(item: WorkItem, count: Int?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Octicon(item.icon, null, tint = item.color)
        Text(titleText(item.title), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text(formatCount(count), style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
    }
}
