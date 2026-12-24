package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** One bar for each day of a month. Touching the chart tells the amount of that day; until then it tells the highest. */
@Composable
internal fun DailyChart(amounts: List<Double>, monthName: String, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val highest = amounts.maxOrNull() ?: return
    var touched by remember(amounts) { mutableStateOf<Int?>(null) }
    val selected = touched
    val summary = if (selected == null) {
        "Highest on $monthName ${amounts.indexOf(highest) + 1}: ${formatDollars(highest)}"
    } else {
        "$monthName ${selected + 1}: ${formatDollars(amounts[selected])}"
    }
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Text(summary, style = PrimerTheme.typography.caption, color = colors.foreground.muted)
        Canvas(
            Modifier.fillMaxWidth().height(72.dp)
                .semantics { contentDescription = "Usage by day. $summary" }
                .pointerInput(amounts) {
                    detectTapGestures { position -> touched = dayAt(position.x, size.width, amounts.size).takeIf { it != touched } }
                }
                .pointerInput(amounts) {
                    detectHorizontalDragGestures { change, _ -> touched = dayAt(change.position.x, size.width, amounts.size) }
                },
        ) {
            val slot = size.width / amounts.size
            val gap = 2.dp.toPx()
            val baseline = size.height - 1.dp.toPx()
            drawRect(colors.border.muted, Offset(0f, baseline), Size(size.width, 1.dp.toPx()))
            amounts.forEachIndexed { index, amount ->
                if (amount <= 0) return@forEachIndexed
                val height = (baseline * (amount / highest)).toFloat().coerceAtLeast(2.dp.toPx())
                val radius = CornerRadius(minOf(3.dp.toPx(), height, (slot - gap) / 2))
                val bar = Rect(index * slot + gap / 2, baseline - height, (index + 1) * slot - gap / 2, baseline)
                val shape = Path().apply { addRoundRect(RoundRect(bar, topLeft = radius, topRight = radius)) }
                drawPath(shape, colors.background.accentEmphasis, alpha = if (selected == null || selected == index) 1f else 0.4f)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            listOf(1, (amounts.size + 1) / 2, amounts.size).forEach {
                Text("$it", style = PrimerTheme.typography.caption, color = colors.foreground.muted)
            }
        }
    }
}

private fun dayAt(x: Float, width: Int, days: Int): Int = (x / width * days).toInt().coerceIn(0, days - 1)
