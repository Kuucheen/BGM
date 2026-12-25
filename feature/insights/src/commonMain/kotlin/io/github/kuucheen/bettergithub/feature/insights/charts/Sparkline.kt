package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** A small line without numbers. Those with the same [max] can be compared with each other. */
@Composable
internal fun Sparkline(values: List<Long>, max: Long, color: Color, modifier: Modifier = Modifier, height: Dp = 40.dp) {
    val baseline = PrimerTheme.colors.border.muted
    Canvas(modifier.fillMaxWidth().height(height)) {
        val inset = 1.dp.toPx()
        val bottom = size.height - inset
        drawLine(baseline, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
        if (values.size < 2 || max <= 0) return@Canvas
        val step = size.width / (values.size - 1)
        val line = Path()
        values.forEachIndexed { index, value ->
            val y = bottom - (bottom - inset) * value / max
            if (index == 0) line.moveTo(0f, y) else line.lineTo(index * step, y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, bottom)
            lineTo(0f, bottom)
            close()
        }
        drawPath(area, color, 0.15f)
        drawPath(line, color, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
    }
}
