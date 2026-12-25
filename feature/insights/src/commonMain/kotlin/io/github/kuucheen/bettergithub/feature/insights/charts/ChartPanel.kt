package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import kotlin.math.abs

/**
 * A [Chart] below the numbers it stands for: the touched ones, or the totals described by [caption].
 * The numbers are above the chart rather than next to the finger, which would hide them.
 */
@Composable
internal fun ChartPanel(
    data: ChartData,
    kind: ChartKind,
    caption: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    selection: ChartSelection = rememberChartSelection(data),
) {
    val index = selection.index
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                data.series.forEach { Readout(it, it.values.getOrNull(index ?: -1) ?: it.total, showColor = data.series.size > 1) }
            }
            Text(
                data.titles.getOrNull(index ?: -1) ?: caption,
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
        Chart(
            data, kind, selection, "Chart of ${data.series.joinToString(" and ") { it.name }} $caption",
            Modifier.padding(start = 16.dp, end = 12.dp), height,
        )
    }
}

@Composable
private fun Readout(series: Series, value: Long, showColor: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showColor) Box(Modifier.align(Alignment.CenterVertically).size(10.dp).background(series.color, CircleShape))
        Text(formatNumber(abs(value)), Modifier.alignByBaseline(), style = PrimerTheme.typography.titleLarge)
        Text(series.name, Modifier.alignByBaseline(), fontWeight = FontWeight.Medium, color = PrimerTheme.colors.foreground.muted)
    }
}
