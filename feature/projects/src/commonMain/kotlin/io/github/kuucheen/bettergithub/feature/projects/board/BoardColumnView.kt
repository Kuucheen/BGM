package io.github.kuucheen.bettergithub.feature.projects.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.shared.AddItemRow
import io.github.kuucheen.bettergithub.feature.projects.shared.GroupTitle
import io.github.kuucheen.bettergithub.feature.projects.shared.OptionDot
import io.github.kuucheen.bettergithub.feature.projects.shared.Sums
import io.github.kuucheen.bettergithub.feature.projects.view.BoardColumn
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent

@Composable
internal fun BoardColumnView(
    column: BoardColumn,
    content: ViewContent,
    fields: List<ProjectField>,
    list: LazyListState,
    drag: BoardDrag,
    board: () -> LayoutCoordinates?,
    isSorted: Boolean,
    actions: BoardActions,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PrimerTheme.colors
    val key = column.group.key
    val target = drag.target?.takeIf { it.column == key && drag.hasMoved }
    // Without a manual order, only the column of a card can be chosen, not its place in there.
    val borderColor = if (target != null && isSorted) colors.border.accentEmphasis else colors.border.default
    Column(modifier.clip(PrimerShape).background(colors.background.inset).border(1.dp, borderColor, PrimerShape)) {
        ColumnHeader(column.group, content.sumFields, onCollapse)
        LazyColumn(
            Modifier.weight(1f, fill = false),
            list,
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp),
        ) {
            column.lanes.forEach { lane ->
                if (content.groupField != null && lane.items.isNotEmpty()) item(key = "lane-${lane.key}") { LaneHeader(lane) }
                items(lane.items, key = { it.id }) { item ->
                    if (target?.beforeId == item.id && !isSorted) DropLine()
                    DisposableEffect(item.id) { onDispose { drag.cards -= item.id } }
                    BoardCard(
                        item,
                        fields,
                        Modifier.padding(vertical = 4.dp).alpha(if (drag.card?.item?.id == item.id) DRAGGED_ALPHA else 1f)
                            .onGloballyPositioned { coordinates ->
                                board()?.takeIf { it.isAttached }?.let {
                                    drag.cards[item.id] = CardPlace(key, lane.key, item, it.localBoundingBoxOf(coordinates))
                                }
                            },
                    ) { actions.onOpen(item) }
                }
                if (target != null && target.beforeId == null && target.lane == lane.key && !isSorted) {
                    item(key = "drop-${lane.key}") { DropLine() }
                }
            }
        }
        actions.onAdd?.let { AddItemRow { it(column) } }
    }
}

private const val DRAGGED_ALPHA = 0.35f

@Composable
private fun ColumnHeader(group: ItemGroup, sums: List<ProjectField>, onCollapse: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GroupTitle(group, Modifier.weight(1f))
            ActionMenu(listOf(MenuItem("Hide cards of this column", Octicons.EyeClosed16, onClick = onCollapse))) { open ->
                KebabButton(open, contentDescription = "Options for ${group.title}")
            }
        }
        group.option?.description?.ifBlank { null }?.let {
            Text(it, Modifier.padding(end = 12.dp), style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
        }
        Sums(group, sums, Modifier.padding(end = 12.dp, top = 2.dp))
    }
}

/** A narrow stand-in for a column whose cards are hidden. */
@Composable
internal fun CollapsedColumn(column: BoardColumn, modifier: Modifier, onExpand: () -> Unit) {
    val colors = PrimerTheme.colors
    Column(
        modifier.width(48.dp).clip(PrimerShape).background(colors.background.inset).border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClickLabel = "Show cards", onClick = onExpand).padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OptionDot(column.group.option?.color ?: OptionColor.GRAY)
        CounterLabel(column.group.items.size)
        Text(
            column.group.title,
            Modifier.weight(1f, fill = false).verticalText(),
            style = PrimerTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Turns a line of text by 90 degrees. */
private fun Modifier.verticalText() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(-(placeable.width - placeable.height) / 2, (placeable.width - placeable.height) / 2) { rotationZ = 90f }
    }
}

@Composable
private fun LaneHeader(lane: ItemGroup) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 4.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        lane.option?.let { OptionDot(it.color, size = 10.dp) }
        Text(
            lane.title,
            Modifier.weight(1f, fill = false),
            style = PrimerTheme.typography.caption,
            fontWeight = FontWeight.SemiBold,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        CounterLabel(lane.items.size)
    }
}

@Composable
private fun DropLine() {
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(3.dp).background(PrimerTheme.colors.border.accentEmphasis, CircleShape))
}
