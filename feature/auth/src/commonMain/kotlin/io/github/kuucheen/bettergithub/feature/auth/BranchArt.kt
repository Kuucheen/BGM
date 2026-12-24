package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** One line of history: it leaves [from] at [start] and joins [to] at [end]. Rows are counted from the top. */
private class Branch(val from: Int, val to: Int, val lane: Int, val start: Int, val end: Int)

private val branches = listOf(
    Branch(from = 0, to = 0, lane = 0, start = -1, end = 12),
    Branch(from = 0, to = 0, lane = 1, start = 1, end = 6),
    Branch(from = 5, to = 5, lane = 5, start = -1, end = 12),
    Branch(from = 5, to = 5, lane = 4, start = 0, end = 3),
    Branch(from = 5, to = 5, lane = 4, start = 5, end = 8),
)

/** Quiet commit graphs along both edges that fade out towards the buttons. */
@Composable
internal fun BranchArt(modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val line = colors.border.muted
    val surface = colors.background.default
    val accents = listOf(colors.foreground.success, colors.foreground.done, colors.foreground.accent)
    Canvas(modifier) {
        val row = 56.dp.toPx()
        branches.forEach { drawBranch(it, row, line) }
        branches.forEachIndexed { index, branch ->
            for (step in maxOf(branch.start + 1, 0) until branch.end) {
                val highlighted = (step + index) % 5 == 2
                drawCommit(Offset(laneX(branch.lane), step * row + row / 2), if (highlighted) accents[(step + index) % accents.size] else line, surface)
            }
        }
        drawRect(Brush.verticalGradient(0.1f to surface.copy(alpha = 0.35f), 0.62f to surface))
    }
}

/** Lanes 0 to 2 lie at the left edge, 3 to 5 at the right one. */
private fun DrawScope.laneX(lane: Int): Float {
    val gap = 26.dp.toPx()
    return if (lane < 3) gap * (lane + 1) else size.width - gap * (6 - lane)
}

private fun DrawScope.drawBranch(branch: Branch, row: Float, color: Color) {
    val lane = laneX(branch.lane)
    val top = branch.start * row + row / 2
    val bottom = branch.end * row + row / 2
    val path = Path().apply {
        moveTo(laneX(branch.from), top)
        cubicTo(laneX(branch.from), top + row / 2, lane, top + row / 2, lane, top + row)
        lineTo(lane, bottom - row)
        cubicTo(lane, bottom - row / 2, laneX(branch.to), bottom - row / 2, laneX(branch.to), bottom)
    }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawCommit(center: Offset, color: Color, surface: Color) {
    drawCircle(surface, 7.dp.toPx(), center)
    drawCircle(color, 5.dp.toPx(), center, style = Stroke(2.dp.toPx()))
}
