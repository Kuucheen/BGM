package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** The inks a chart is drawn with, apart from the colors of its series. */
internal class ChartInk(val grid: Color, val baseline: Color, val surface: Color, val crosshair: Color)

/**
 * A chart whose values can be read by tapping or by dragging a finger sideways over it.
 * Screen readers treat it like a slider that steps through the positions.
 */
@Composable
internal fun Chart(
    data: ChartData,
    kind: ChartKind,
    selection: ChartSelection,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val colors = PrimerTheme.colors
    val ink = ChartInk(colors.border.muted, colors.border.default, colors.background.default, colors.foreground.muted)
    val labels = ChartLabels(
        rememberTextMeasurer(), PrimerTheme.typography.caption.copy(color = colors.foreground.muted),
    )
    val scale = remember(data, kind) { ChartScale.of(data.series.flatMap { it.values }, containsZero = kind != ChartKind.Lines) }
    var axis by remember { mutableStateOf<ChartAxis?>(null) }
    val haptics = LocalHapticFeedback.current
    val select by rememberUpdatedState { index: Int? ->
        if (index != selection.index) {
            selection.index = index
            if (index != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = description
                stateDescription = selection.index?.let(data::describe) ?: data.describeTotals()
                if (data.size > 1) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        (selection.index ?: 0).toFloat(), 0f..(data.size - 1).toFloat(), data.size - 2,
                    )
                    setProgress { target ->
                        select(target.roundToInt().coerceIn(data.titles.indices))
                        true
                    }
                }
            }
            .pointerInput(data) {
                detectTapGestures { offset -> axis?.indexAt(offset.x).let { select(if (it == selection.index) null else it) } }
            }
            .pointerInput(data) {
                detectHorizontalDragGestures(onDragStart = { select(axis?.indexAt(it.x)) }) { change, _ ->
                    select(axis?.indexAt(change.position.x))
                }
            },
    ) {
        if (data.size == 0) return@Canvas
        val plot = plotArea(scale, labels)
        val positions = ChartAxis(plot.left, plot.right, data.size, inSlots = kind == ChartKind.Bars)
        axis = positions
        drawGrid(scale, plot, labels, ink)
        drawTicks(data.ticks, positions, plot, labels)
        when (kind) {
            ChartKind.Bars -> drawBars(data.series, positions, scale, plot, selection.index)
            ChartKind.Areas, ChartKind.Lines -> drawLines(
                data.series, positions, scale, plot, selection.index, ink, isFilled = kind == ChartKind.Areas,
            )
        }
    }
}

private fun ChartData.describe(index: Int): String =
    titles[index] + ": " + series.joinToString { "${formatNumber(abs(it.values[index]))} ${it.name}" }

private fun ChartData.describeTotals(): String = series.joinToString { "${formatNumber(abs(it.total))} ${it.name}" }
