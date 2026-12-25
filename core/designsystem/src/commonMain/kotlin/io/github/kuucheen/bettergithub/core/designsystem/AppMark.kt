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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon

private val head = PathParser().parsePathString(AppIcon.HEAD).toPath()
private val body = PathParser().parsePathString(AppIcon.BODY).toPath()

/** The app's own icon: a cat that looks over the edge. Looks the same in every theme. */
@Composable
fun AppMark(icon: AppIcon, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val shape = RoundedCornerShape(size / 4)
    // Without a border, the icon would blend into the background of dark themes.
    val border = if (PrimerTheme.colors.isDark) PrimerTheme.colors.border.default else Color.Transparent
    Canvas(modifier.size(size).clip(shape).background(AppIcon.background).border(1.dp, border, shape)) {
        // Launchers show 72 of the 108 units that the icon is drawn in.
        scale(this.size.minDimension / 72f, pivot = Offset.Zero) {
            translate(left = -18f, top = -18f) {
                drawPath(head, icon.head)
                drawPath(body, icon.body)
            }
        }
    }
}
