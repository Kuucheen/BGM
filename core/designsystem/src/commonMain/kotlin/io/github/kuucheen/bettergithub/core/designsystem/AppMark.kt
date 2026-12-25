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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes

// The same as in the launcher icon, which uses 72 of 108 units.
private val head = PathParser().parsePathString(
    "M31 58V35.2C31 31.4 34.4 29.9 37.3 31.9L46.6 38.4C51.4 37.2 56.6 37.2 61.4 38.4L70.7 31.9" +
        "C73.6 29.9 77 31.4 77 35.2V58C77 70.6 67.4 77.5 54 77.5S31 70.6 31 58Z",
).toPath()
private val merge = PathParser().parsePathString("M44 54V58Q44 67 54 67Q64 67 64 58V54").toPath()

/** The app's own icon: a cat whose face is a merge. It looks the same in every theme, like the launcher icon. */
@Composable
fun AppMark(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val dark = PrimerThemes.Dark
    val light = PrimerThemes.Light
    val shape = RoundedCornerShape(size / 4)
    Canvas(modifier.size(size).clip(shape).background(dark.background.default).border(1.dp, PrimerTheme.colors.border.default, shape)) {
        scale(this.size.minDimension / 72f, pivot = Offset.Zero) {
            translate(left = -18f, top = -18f) {
                drawPath(head, dark.foreground.default)
                drawPath(merge, dark.background.default, style = Stroke(width = 3.2f))
                drawCircle(light.foreground.success, radius = 4.3f, center = Offset(44f, 54f))
                drawCircle(light.foreground.success, radius = 4.3f, center = Offset(64f, 54f))
                drawCircle(light.foreground.done, radius = 4.3f, center = Offset(54f, 67f))
            }
        }
    }
}
