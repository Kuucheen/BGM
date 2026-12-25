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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes

// The same as in the launcher icon, which uses 72 of 108 units.
private val disc = PathParser().parsePathString(
    "M34.05 74.92A28.5 28.5 0 0 1 25.5 54.6A28.5 28.5 0 0 1 54 26.1A28.5 28.5 0 0 1 74.15 34.44Q74.48 34.76 74.3 " +
        "35.13A8.08 8.08 0 0 0 73.31 47.89Q73.42 48 73.38 47.72A19.38 19.38 0 0 1 65.5 63.36L64.75 63.9C62.4 65.6 59.82 " +
        "64.45 59.69 62.04L59.4 56.79Q59.39 56.58 59.58 56.5A12.34 9.79 0 0 0 66 45.39L65.93 35.13Q65.88 34.08 64.78 " +
        "34.48L58.25 38.33Q57.9 38.48 57.02 38.26A12.34 9.79 0 0 0 50.98 38.26Q50.1 38.48 49.75 38.33L43.22 34.48Q42.12 " +
        "34.08 42.07 35.13L42 45.39A12.34 9.79 0 0 0 48.42 56.5Q48.61 56.58 48.6 56.79L48.31 62.04C48.18 64.45 45.6 65.6 " +
        "43.25 63.9L42.5 63.36A19.38 19.38 0 0 1 34.98 44.04C35.3 42.7 35 42.05 34 42.09C33.2 42.12 32.9 42.55 32.21 " +
        "43.92A24.7 24.7 0 0 0 29.3 55.55A24.7 30.88 0 0 0 34.51 74.42Q34.55 74.98 34.05 74.92ZM73.95 74.92A28.5 28.5 0 " +
        "0 0 82.04 49.7Q81.97 49.32 81.6 49.42A8.08 8.08 0 0 1 78.4 49.94Q78.08 49.98 78.14 50.3A24.7 24.7 0 0 1 78.7 " +
        "55.55A24.7 30.88 0 0 1 73.49 74.42Q73.45 74.98 73.95 74.92Z",
).toPath()

/** The app's own icon: a cat whose raised tail ends in a commit on the edge of a disc. Looks the same in every theme. */
@Composable
fun AppMark(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val dark = PrimerThemes.Dark
    val shape = RoundedCornerShape(size / 4)
    Canvas(modifier.size(size).clip(shape).background(dark.background.default).border(1.dp, PrimerTheme.colors.border.default, shape)) {
        scale(this.size.minDimension / 72f, pivot = Offset.Zero) {
            translate(left = -18f, top = -18f) {
                drawPath(disc, dark.foreground.default)
                drawCircle(dark.foreground.success, radius = 5.89f, center = Offset(78.7f, 41.87f))
            }
        }
    }
}
