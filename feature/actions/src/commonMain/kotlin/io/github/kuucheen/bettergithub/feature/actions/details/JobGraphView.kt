package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberNow

private val NODE_WIDTH = 176.dp
private val NODE_HEIGHT = 44.dp
private val NODE_GAP = 10.dp
private val STAGE_GAP = 40.dp

/** Jobs from left to right in the order they run, connected by lines. */
@Composable
fun JobGraphView(nodes: List<GraphNode>, onOpen: (GraphNode) -> Unit, modifier: Modifier = Modifier) {
    val stages = remember(nodes) { nodes.groupBy { it.stage }.toList().sortedBy { it.first }.map { it.second } }
    val places = remember(stages) {
        stages.flatMapIndexed { column, stage -> stage.mapIndexed { row, node -> node.key to (column to row) } }.toMap()
    }
    val line = PrimerTheme.colors.border.default
    val width = (NODE_WIDTH + STAGE_GAP) * stages.size - STAGE_GAP
    val height = (NODE_HEIGHT + NODE_GAP) * stages.maxOf { it.size } - NODE_GAP
    Box(modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted).horizontalScroll(rememberScrollState()).padding(16.dp)) {
        Box(Modifier.size(width, height)) {
            Canvas(Modifier.fillMaxSize()) {
                nodes.forEach { node ->
                    node.needs.forEach { need -> drawConnection(places.getValue(need), places.getValue(node.key), line) }
                }
            }
            nodes.forEach { node ->
                val (column, row) = places.getValue(node.key)
                NodeCard(node, Modifier.offset((NODE_WIDTH + STAGE_GAP) * column, (NODE_HEIGHT + NODE_GAP) * row)) { onOpen(node) }
            }
        }
    }
}

@Composable
private fun NodeCard(node: GraphNode, modifier: Modifier, onClick: () -> Unit) {
    val now = rememberNow(node.state == RunState.InProgress)
    Row(
        modifier.size(NODE_WIDTH, NODE_HEIGHT).clip(PrimerShape).background(PrimerTheme.colors.background.default)
            .border(1.dp, PrimerTheme.colors.border.default, PrimerShape).clickable(enabled = node.jobs.isNotEmpty(), onClick = onClick)
            .padding(horizontal = 10.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        RunStateIcon(node.state)
        Text(
            node.title, Modifier.weight(1f), style = PrimerTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val detail = if (node.jobs.size > 1) {
            "${node.jobs.count { it.state.isFinished }}/${node.jobs.size}"
        } else {
            node.jobs.singleOrNull()?.duration(now)?.formatShort()
        }
        if (detail != null) Text(detail, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1)
    }
}

private fun DrawScope.drawConnection(from: Pair<Int, Int>, to: Pair<Int, Int>, color: Color) {
    fun x(column: Int) = ((NODE_WIDTH + STAGE_GAP) * column).toPx()
    fun y(row: Int) = ((NODE_HEIGHT + NODE_GAP) * row + NODE_HEIGHT / 2).toPx()
    val start = Offset(x(from.first) + NODE_WIDTH.toPx(), y(from.second))
    val end = Offset(x(to.first), y(to.second))
    // The curve happens in the last gap, so that lines which skip a stage stay behind the cards.
    val bend = end.x - STAGE_GAP.toPx()
    val middle = bend + STAGE_GAP.toPx() / 2
    val path = Path().apply {
        moveTo(start.x, start.y)
        lineTo(bend, start.y)
        cubicTo(middle, start.y, middle, end.y, end.x, end.y)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx()))
}
