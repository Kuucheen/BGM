package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatNumber
import kotlin.math.abs

private const val FADED = 0.4f
private const val WASH = 0.12f

/** Measures the texts next to a chart. */
internal class ChartLabels(private val measurer: TextMeasurer, private val style: TextStyle) {
    fun measure(text: String): TextLayoutResult = measurer.measure(text, style, maxLines = 1)
}

/** Full numbers while they are short, and one style for the whole axis. */
private fun ChartScale.label(value: Long): String =
    if (maxOf(max, -min) < 10_000) formatNumber(abs(value)) else formatCount(abs(value))

/** What remains for the data between the numbers on the left and the labels below. */
internal fun DrawScope.plotArea(scale: ChartScale, labels: ChartLabels): Rect {
    val numbers = scale.lines.map { labels.measure(scale.label(it)).size }
    val textHeight = numbers.maxOf { it.height }
    return Rect(
        left = numbers.maxOf { it.width } + 8.dp.toPx(),
        top = textHeight / 2f,
        right = size.width - 4.dp.toPx(),
        bottom = size.height - textHeight - 6.dp.toPx(),
    )
}

private fun ChartScale.yOf(value: Long, plot: Rect): Float = plot.bottom - fractionOf(value) * plot.height

internal fun DrawScope.drawGrid(scale: ChartScale, plot: Rect, labels: ChartLabels, ink: ChartInk) {
    for (value in scale.lines) {
        val y = scale.yOf(value, plot)
        drawLine(if (value == 0L) ink.baseline else ink.grid, Offset(plot.left, y), Offset(plot.right, y), 1.dp.toPx())
        val text = labels.measure(scale.label(value))
        drawText(text, topLeft = Offset(plot.left - 8.dp.toPx() - text.size.width, y - text.size.height / 2f))
    }
}

/** Leaves out labels that would touch the one before. */
internal fun DrawScope.drawTicks(ticks: List<AxisTick>, axis: ChartAxis, plot: Rect, labels: ChartLabels) {
    var free = 0f
    for (tick in ticks) {
        val text = labels.measure(tick.text)
        val left = (axis.centerOf(tick.index) - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
        if (left < free) continue
        drawText(text, topLeft = Offset(left, plot.bottom + 6.dp.toPx()))
        free = left + text.size.width + 10.dp.toPx()
    }
}

internal fun DrawScope.drawBars(series: List<Series>, axis: ChartAxis, scale: ChartScale, plot: Rect, selected: Int?) {
    val gap = minOf(2.dp.toPx(), axis.slotWidth * 0.3f)
    val width = (axis.slotWidth - gap).coerceAtMost(24.dp.toPx())
    val zero = scale.yOf(0, plot)
    for (row in series) {
        row.values.forEachIndexed { index, value ->
            if (value == 0L) return@forEachIndexed
            // Even the smallest value stays visible next to a very large one.
            val length = (zero - scale.yOf(value, plot)).let { if (value > 0) maxOf(it, 1.dp.toPx()) else minOf(it, -1.dp.toPx()) }
            val left = axis.centerOf(index) - width / 2
            val alpha = if (selected == null || selected == index) 1f else FADED
            drawPath(bar(left, width, zero, zero - length), row.color, alpha)
        }
    }
}

/** A bar that is rounded where the data ends and square where it starts. */
private fun DrawScope.bar(left: Float, width: Float, from: Float, to: Float): Path {
    val radius = CornerRadius(minOf(4.dp.toPx(), width / 2, abs(to - from)))
    val none = CornerRadius.Zero
    val shape = if (to < from) {
        RoundRect(Rect(left, to, left + width, from), radius, radius, none, none)
    } else {
        RoundRect(Rect(left, from, left + width, to), none, none, radius, radius)
    }
    return Path().apply { addRoundRect(shape) }
}

internal fun DrawScope.drawLines(
    series: List<Series>,
    axis: ChartAxis,
    scale: ChartScale,
    plot: Rect,
    selected: Int?,
    ink: ChartInk,
    isFilled: Boolean,
) {
    for (row in series) {
        val line = Path()
        row.values.forEachIndexed { index, value ->
            if (index == 0) line.moveTo(axis.centerOf(0), scale.yOf(value, plot)) else line.lineTo(
                axis.centerOf(index), scale.yOf(value, plot),
            )
        }
        if (isFilled) {
            val area = Path().apply {
                addPath(line)
                lineTo(axis.centerOf(row.values.lastIndex), scale.yOf(0, plot))
                lineTo(axis.centerOf(0), scale.yOf(0, plot))
                close()
            }
            drawPath(area, row.color, WASH)
        }
        drawPath(line, row.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (selected != null) {
        val x = axis.centerOf(selected)
        drawLine(ink.crosshair, Offset(x, plot.top), Offset(x, plot.bottom), 1.dp.toPx())
    }
    // Without a selection the dots mark the most recent values.
    val marked = selected ?: (axis.count - 1)
    for (row in series) {
        val center = Offset(axis.centerOf(marked), scale.yOf(row.values[marked], plot))
        drawCircle(ink.surface, 6.dp.toPx(), center)
        drawCircle(row.color, 4.dp.toPx(), center)
    }
}
