package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/** Scrolls [header] away together with [content], and brings it back when the content is at its top again. */
@Composable
fun CollapsingHeader(header: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { CollapseState() }
    Column(modifier.nestedScroll(state)) {
        Box(
            Modifier.clipToBounds().layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                state.height = placeable.height.toFloat()
                val hidden = state.hidden.coerceAtMost(state.height).roundToInt()
                layout(placeable.width, placeable.height - hidden) { placeable.place(0, -hidden) }
            },
        ) { header() }
        Box(Modifier.weight(1f)) { content() }
    }
}

private class CollapseState : NestedScrollConnection {
    var height = 0f
    var hidden by mutableFloatStateOf(0f)

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0) move(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0) move(available.y) else Offset.Zero

    private fun move(distance: Float): Offset {
        val before = hidden
        hidden = (hidden - distance).coerceIn(0f, height)
        return Offset(0f, before - hidden)
    }
}
