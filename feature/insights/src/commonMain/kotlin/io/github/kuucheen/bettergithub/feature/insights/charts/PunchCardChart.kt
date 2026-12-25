package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

private val DAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

/** The busiest hour of the week, as day and hour. */
internal fun List<List<Long>>.peak(): Pair<Int, Int> {
    val hours = flatMapIndexed { day, hours -> hours.indices.map { day to it } }
    return hours.maxBy { (day, hour) -> this[day][hour] }
}

private fun hourRange(hour: Int): String = "${hour.toString().padStart(2, '0')}:00–${((hour + 1) % 24).toString().padStart(2, '0')}:00"

/** Seven days by 24 hours. The more was done, the stronger the [color]. */
@Composable
internal fun PunchCardChart(card: List<List<Long>>, color: Color, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val style = PrimerTheme.typography.caption.copy(color = colors.foreground.muted)
    val measurer = rememberTextMeasurer()
    val peak = remember(card) { card.peak() }
    var selected by remember(card) { mutableStateOf<Pair<Int, Int>?>(null) }
    val (day, hour) = selected ?: peak
    val max = card[peak.first][peak.second].coerceAtLeast(1)
    val readout = "${DAYS[day]}, ${hourRange(hour)}: ${formatNumber(card[day][hour])} commits"

    Column(modifier, Arrangement.spacedBy(10.dp)) {
        Text(if (selected == null) "Busiest on $readout" else readout, style = PrimerTheme.typography.bodySmall)
        Canvas(
            Modifier.fillMaxWidth().height(188.dp)
                .semantics { contentDescription = "Commits by day and hour. Busiest on $readout" }
                .pointerInput(card) {
                    detectTapGestures { offset ->
                        val left = DAY_WIDTH.toPx()
                        val row = (offset.y / ((size.height - LABEL_HEIGHT.toPx()) / 7)).toInt().coerceIn(0, 6)
                        val column = ((offset.x - left) / ((size.width - left) / 24)).toInt().coerceIn(0, 23)
                        selected = (row to column).takeIf { it != selected }
                    }
                },
        ) {
            val left = DAY_WIDTH.toPx()
            val cell = Size((size.width - left) / 24, (size.height - LABEL_HEIGHT.toPx()) / 7)
            val inner = Size(cell.width - 2.dp.toPx(), cell.height - 2.dp.toPx())
            val corner = CornerRadius(2.dp.toPx())
            card.forEachIndexed { row, hours ->
                val name = measurer.measure(DAYS[row].take(3), style)
                drawText(name, topLeft = Offset(0f, row * cell.height + (cell.height - name.size.height) / 2))
                hours.forEachIndexed { column, commits ->
                    val position = Offset(left + column * cell.width, row * cell.height)
                    drawRoundRect(colors.background.muted, position, inner, corner)
                    if (commits > 0) drawRoundRect(color, position, inner, corner, alpha = 0.15f + 0.85f * commits / max)
                    if (selected == row to column) drawRoundRect(colors.foreground.default, position, inner, corner, Stroke(2.dp.toPx()))
                }
            }
            for (column in 0 until 24 step 6) {
                val label = measurer.measure("${column.toString().padStart(2, '0')}:00", style)
                drawText(label, topLeft = Offset(left + column * cell.width, size.height - label.size.height))
            }
        }
    }
}

private val DAY_WIDTH = 34.dp
private val LABEL_HEIGHT = 22.dp
