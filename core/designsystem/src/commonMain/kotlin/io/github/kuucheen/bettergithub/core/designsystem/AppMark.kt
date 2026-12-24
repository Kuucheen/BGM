package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes

/** The app's own icon: a branch and its merge. It looks the same in every theme, like the launcher icon. */
@Composable
fun AppMark(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val colors = PrimerThemes.Dark
    val shape = RoundedCornerShape(size / 4)
    Canvas(modifier.size(size).clip(shape).background(colors.background.default).border(1.dp, PrimerTheme.colors.border.default, shape)) {
        // The coordinates of the launcher icon, whose drawing fills 60 of 108 units around (55, 54).
        scale(this.size.minDimension / 72f, pivot = Offset.Zero) {
            translate(left = -19f, top = -18f) {
                val stroke = Stroke(width = 5f, cap = StrokeCap.Round)
                val line = colors.foreground.default
                drawLine(line, Offset(42f, 45f), Offset(42f, 63f), stroke.width)
                drawPath(Path().apply { moveTo(42f, 45f); cubicTo(42f, 54f, 52f, 56f, 60f, 56f) }, line, style = stroke)
                fun commit(x: Float, y: Float, color: Color) = drawCircle(color, radius = 8f, center = Offset(x, y), style = stroke)
                commit(42f, 37f, colors.foreground.success)
                commit(42f, 71f, line)
                commit(68f, 56f, colors.foreground.done)
            }
        }
    }
}
