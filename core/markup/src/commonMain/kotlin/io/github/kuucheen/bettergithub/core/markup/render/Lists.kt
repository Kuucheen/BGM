package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.ListItem
import io.github.kuucheen.bettergithub.core.markup.html.ListMarker
import io.github.kuucheen.bettergithub.core.markup.html.itemGap

@Composable
internal fun ListView(list: Block.Items) {
    val markup = LocalMarkup.current
    val markerWidth = markerWidth(list.labelLength)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(markup.gap(itemGap(list)))) {
        list.items.forEach { ItemView(it, markerWidth) }
    }
}

/** Leaves enough room for the longest number, so that the text of all items starts at the same place. */
@Composable
private fun markerWidth(labelLength: Int): Dp {
    val fontSize = with(LocalDensity.current) { LocalMarkup.current.text.fontSize.toDp() }
    return maxOf(24.dp, fontSize * (labelLength * DIGIT_WIDTH) + NUMBER_GAP)
}

@Composable
private fun ItemView(item: ListItem, markerWidth: Dp) {
    Row(Modifier.fillMaxWidth()) {
        DisableSelection { Marker(item.marker, markerWidth) }
        Blocks(item.blocks, Modifier.weight(1f).alignBy(FirstBaseline))
    }
}

@Composable
private fun RowScope.Marker(marker: ListMarker, width: Dp) = when (marker) {
    is ListMarker.Bullet -> Bullet(marker.depth, Modifier.width(width).alignBy { it.measuredHeight })
    is ListMarker.Number -> BasicText(
        marker.label,
        Modifier.width(width).padding(end = NUMBER_GAP).alignBy(FirstBaseline),
        style = LocalMarkup.current.text.copy(textAlign = TextAlign.End),
        maxLines = 1,
        softWrap = false,
    )
    is ListMarker.Task -> TaskCheckbox(marker, Modifier.width(TASK_WIDTH))
}

/** A dot whose lower edge is the baseline of the text next to it. */
@Composable
private fun Bullet(depth: Int, modifier: Modifier) {
    val text = LocalMarkup.current.text
    val fontSize = with(LocalDensity.current) { text.fontSize.toDp() }
    Canvas(modifier.height(fontSize)) {
        val radius = 0.17f * fontSize.toPx()
        val center = Offset(size.width - 11.dp.toPx(), size.height - 0.33f * fontSize.toPx())
        when (depth) {
            0 -> drawCircle(text.color, radius, center)
            1 -> drawCircle(text.color, radius, center, style = Stroke(1.dp.toPx()))
            else -> drawRect(text.color, center - Offset(radius, radius), Size(2 * radius, 2 * radius))
        }
    }
}

@Composable
private fun RowScope.TaskCheckbox(task: ListMarker.Task, modifier: Modifier) {
    val toggle = LocalMarkup.current.actions.toggleTask
    // Puts the box, which has a margin of its own, onto the baseline of the text.
    val belowBaseline = with(LocalDensity.current) { 8.dp.roundToPx() }
    Box(modifier.alignBy { it.measuredHeight - belowBaseline }, Alignment.CenterStart) {
        Checkbox(
            checked = task.isChecked,
            onCheckedChange = toggle?.let { { isChecked -> it(task.index, isChecked) } },
            modifier = Modifier.offset(x = (-4).dp)
                .semantics { contentDescription = if (task.isChecked) "Completed task" else "Incomplete task" },
        )
    }
}

private const val DIGIT_WIDTH = 0.6f
private val NUMBER_GAP = 7.dp
private val TASK_WIDTH = 26.dp
