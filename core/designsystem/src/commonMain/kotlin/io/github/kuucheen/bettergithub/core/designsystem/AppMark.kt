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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes

// The same as in the launcher icon, which uses 72 of 108 units.
private val disc = PathParser().parsePathString(
    "M83 54C83 67.11 74.3 78.19 62.36 81.78L62.36 78.33Q66.21 77.02 68.33 73.13Q69.63 70.74 71.06 70.32L69.94 " +
        "66.48Q66.91 67.36 64.82 71.22Q63.74 73.21 62.85 73.86Q62.63 74.02 62.36 74.17L62.36 69.93C62.36 67.55 61.79 " +
        "65.65 60.27 64.22C67.3 63.37 72.33 59.38 72.33 52.16C72.33 49.31 71.48 46.74 69.68 44.56C70.34 42.47 70.34 39.62" +
        " 69.2 37.44C66.92 37.53 64.17 38.86 61.6 40.95C59.32 40.28 56.85 40 54 40C51.15 40 48.68 40.28 46.4 40.95C43.83 " +
        "38.86 41.08 37.53 38.8 37.44C37.66 39.62 37.66 42.47 38.33 44.56C36.52 46.74 35.67 49.31 35.67 52.16C35.67 59.38" +
        " 40.7 63.37 47.73 64.22C46.21 65.65 45.64 67.55 45.64 69.93L45.64 81.78C33.7 78.19 25 67.11 25 54C25 37.98 37.98" +
        " 25 54 25C70.02 25 83 37.98 83 54Z",
).toPath().apply { fillType = PathFillType.EvenOdd }

/** The app's own icon: a cat in a disc whose tail ends in a commit. It looks the same in every theme, like the launcher icon. */
@Composable
fun AppMark(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val dark = PrimerThemes.Dark
    val light = PrimerThemes.Light
    val shape = RoundedCornerShape(size / 4)
    Canvas(modifier.size(size).clip(shape).background(dark.background.default).border(1.dp, PrimerTheme.colors.border.default, shape)) {
        scale(this.size.minDimension / 72f, pivot = Offset.Zero) {
            translate(left = -18f, top = -18f) {
                drawPath(disc, dark.foreground.default)
                drawCircle(light.background.successEmphasis, radius = 4.6f, center = Offset(71.2f, 68f))
            }
        }
    }
}
