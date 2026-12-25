package io.github.kuucheen.bettergithub.feature.projects.roadmap

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.board.ItemIcon
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.Zoom
import io.github.kuucheen.bettergithub.feature.projects.model.today
import io.github.kuucheen.bettergithub.feature.projects.shared.AddItemRow
import io.github.kuucheen.bettergithub.feature.projects.shared.GroupHeader
import io.github.kuucheen.bettergithub.feature.projects.shared.colors
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val RowHeight = 48.dp
private val BarHeight = 32.dp
private val ArrowWidth = 36.dp

/** Items as bars on a calendar. The titles stay visible even while their bars are out of sight. */
@Composable
internal fun Roadmap(
    content: ViewContent,
    viewId: String,
    zoom: Zoom,
    onZoom: (Zoom) -> Unit,
    onOpen: (ProjectItem) -> Unit,
    onAdd: ((ItemGroup) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val today = remember { today() }
    val items = content.groups.flatMap { it.items }
    val timeline = remember(items, content.startField, content.targetField, zoom) {
        Timeline.covering(items.mapNotNull { it.span(content.startField, content.targetField) }, today, zoom)
    }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewport = constraints.maxWidth
        val dayWidth = with(LocalDensity.current) { zoom.dpPerDay.dp.toPx() }
        val todayPosition = (timeline.offsetOf(today) * dayWidth - viewport / 3f).roundToInt().coerceAtLeast(0)
        // Keeps the day at the left edge when the zoom or the first day changes.
        val scroll = remember(viewId, zoom, timeline.start) { ScrollState(todayPosition) }
        var collapsed by rememberSaveable(viewId) { mutableStateOf(emptyList<String>()) }
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                SegmentedControl(Zoom.entries.map { it.title }, zoom.ordinal, { onZoom(Zoom.entries[it]) })
                Button("Today", { scope.launch { scroll.animateScrollTo(todayPosition) } }, size = ButtonSize.Small)
            }
            if (content.startField == null) {
                Banner("Add a date or iteration field to this project to place its items on the roadmap.", Modifier.padding(16.dp))
            }
            val canvas = RoadmapCanvas(timeline, scroll, zoom, timeline.offsetOf(today), viewport, dayWidth)
            LazyColumn(Modifier.fillMaxSize()) {
                stickyHeader(key = "header") { CalendarHeader(canvas) }
                content.groups.forEach { group ->
                    val isCollapsed = group.key in collapsed
                    if (content.groupField != null) {
                        item(key = "group-${group.key}") {
                            GroupHeader(group, content.sumFields, isCollapsed) {
                                collapsed = if (isCollapsed) collapsed - group.key else collapsed + group.key
                            }
                        }
                    }
                    if (!isCollapsed) {
                        items(group.items, key = { it.id }) { item ->
                            val span = item.span(content.startField, content.targetField)?.let(timeline::limit)
                            ItemRow(item, span, group.option?.color, canvas) { onOpen(item) }
                        }
                        if (onAdd != null) item(key = "add-${group.key}") { AddItemRow { onAdd(group) } }
                    }
                }
            }
        }
    }
}

/** What all rows need to know to draw the same part of the calendar. */
private class RoadmapCanvas(
    val timeline: Timeline,
    val scroll: ScrollState,
    val zoom: Zoom,
    val today: Int,
    val viewport: Int,
    val dayWidth: Float,
) {
    val width: Dp get() = (timeline.days * zoom.dpPerDay).dp
}

@Composable
private fun CalendarHeader(canvas: RoadmapCanvas) {
    val colors = PrimerTheme.colors
    Column(Modifier.background(colors.background.default)) {
        Divider()
        Box(Modifier.horizontalScroll(canvas.scroll)) {
            Box(Modifier.width(canvas.width).height(48.dp)) {
                canvas.timeline.upperTicks.forEach { tick ->
                    TickText(tick, canvas, 6.dp, colors.foreground.default, FontWeight.SemiBold)
                }
                canvas.timeline.lowerTicks.forEach { tick -> TickText(tick, canvas, 26.dp, colors.foreground.muted, FontWeight.Normal) }
                Box(
                    Modifier.offset { IntOffset((canvas.today * canvas.dayWidth).roundToInt() - 4.dp.roundToPx(), 40.dp.roundToPx()) }
                        .size(8.dp).background(colors.background.dangerEmphasis, CircleShape),
                )
            }
        }
        Divider(color = colors.border.default)
    }
}

@Composable
private fun TickText(tick: Tick, canvas: RoadmapCanvas, top: Dp, color: Color, weight: FontWeight) {
    Text(
        tick.text,
        Modifier.offset((tick.offset * canvas.zoom.dpPerDay).dp + 4.dp, top),
        style = PrimerTheme.typography.caption,
        color = color,
        fontWeight = weight,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun ItemRow(item: ProjectItem, span: Span?, color: OptionColor?, canvas: RoadmapCanvas, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    val barColors = (color ?: OptionColor.BLUE).colors()
    Box(Modifier.fillMaxWidth().height(RowHeight).clickable(onClick = onClick)) {
        Box(Modifier.horizontalScroll(canvas.scroll)) {
            Box(
                Modifier.width(canvas.width).height(RowHeight).drawBehind {
                    canvas.timeline.upperTicks.forEach { tick ->
                        val x = tick.offset * canvas.dayWidth
                        drawLine(colors.border.muted, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    }
                    val x = canvas.today * canvas.dayWidth
                    drawLine(colors.background.dangerEmphasis, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                },
            ) {
                if (span != null) {
                    Box(
                        Modifier.align(Alignment.CenterStart).offset((canvas.timeline.offsetOf(span.start) * canvas.zoom.dpPerDay).dp)
                            .width((span.days * canvas.zoom.dpPerDay).dp.coerceAtLeast(8.dp)).height(BarHeight)
                            .background(barColors.background, PrimerShape).border(1.dp, barColors.border, PrimerShape),
                    )
                }
            }
        }
        ItemLabel(item, span, canvas)
    }
}

/** Where the bar of an item is compared to the visible days. */
private enum class BarSide { Left, Visible, Right, None }

/** The title starts with its bar and stops at the edges of the screen. Arrows lead to bars beyond them. */
@Composable
private fun BoxScope.ItemLabel(item: ProjectItem, span: Span?, canvas: RoadmapCanvas) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val start = span?.let { canvas.timeline.offsetOf(it.start) * canvas.dayWidth } ?: 0f
    val end = span?.let { start + it.days * canvas.dayWidth } ?: 0f
    val side by remember(item, span, canvas) {
        derivedStateOf {
            val left = canvas.scroll.value
            val margin = with(density) { 64.dp.toPx() }
            when {
                span == null -> BarSide.None
                end < left -> BarSide.Left
                start > left + canvas.viewport - margin -> BarSide.Right
                else -> BarSide.Visible
            }
        }
    }
    Row(
        Modifier.align(Alignment.CenterStart).offset {
            val x = when (side) {
                BarSide.Visible -> (start - canvas.scroll.value).coerceAtLeast(0f)
                BarSide.Left -> ArrowWidth.toPx()
                else -> 0f
            }
            IntOffset(x.roundToInt() + 8.dp.roundToPx(), 0)
        }.padding(end = 48.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        val muted = PrimerTheme.colors.foreground.muted
        ItemIcon(item)
        Text(
            item.title,
            Modifier.weight(1f, fill = false),
            style = PrimerTheme.typography.bodySmall,
            color = if (side == BarSide.Visible) PrimerTheme.colors.foreground.default else muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (side == BarSide.None) Text("No dates", style = PrimerTheme.typography.caption, color = muted, maxLines = 1)
    }
    if (side == BarSide.Left || side == BarSide.Right) {
        IconButton(
            if (side == BarSide.Left) Octicons.ArrowLeft16 else Octicons.ArrowRight16,
            "Scroll to ${item.title}",
            { scope.launch { canvas.scroll.animateScrollTo((start - canvas.viewport / 4f).roundToInt().coerceAtLeast(0)) } },
            Modifier.align(if (side == BarSide.Left) Alignment.CenterStart else Alignment.CenterEnd),
            iconSize = 16.dp,
        )
    }
}
