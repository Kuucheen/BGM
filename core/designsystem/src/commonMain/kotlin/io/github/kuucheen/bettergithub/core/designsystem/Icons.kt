package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icons that point forward or back, which is the other way around in languages written from right to left. */
private val DIRECTIONS = listOf("arrow-left", "arrow-right", "chevron-left", "chevron-right")

internal fun octicon(name: String, width: Int, height: Int, vararg paths: String): Lazy<ImageVector> =
    lazy(LazyThreadSafetyMode.NONE) {
        val isDirectional = DIRECTIONS.any { it in name }
        ImageVector.Builder(name, width.dp, height.dp, width.toFloat(), height.toFloat(), autoMirror = isDirectional).apply {
            paths.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
        }.build()
    }

/**
 * Shows an icon in [tint]. [contentDescription] is read aloud; pass null when the text next to the icon says it all.
 */
@Composable
fun Octicon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 16.dp,
) {
    Icon(icon, contentDescription, modifier.size(size), tint)
}
