package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/**
 * Rows that can be put into another order by dragging the handle, which [row] has to place somewhere.
 * [onReorder] is called once, when the user lets go.
 */
@Composable
fun <T : Any> ReorderableColumn(
    items: List<T>,
    name: (T) -> String,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, handle: @Composable () -> Unit) -> Unit,
) {
    var order by remember(items) { mutableStateOf(items) }
    var dragged by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<T, Int>() }

    fun move(item: T, by: Int): Boolean {
        val from = order.indexOf(item)
        val to = from + by
        if (to !in order.indices) return false
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }

    fun drag(item: T, distance: Float) {
        offset += distance
        val direction = if (offset > 0) 1 else -1
        val neighbor = order.getOrNull(order.indexOf(item) + direction) ?: return
        val height = heights[neighbor] ?: return
        if (offset * direction > height / 2 && move(item, direction)) offset -= height * direction
    }

    fun drop() {
        dragged = null
        offset = 0f
        if (order != items) onReorder(order)
    }

    Column(modifier) {
        order.forEach { item ->
            key(item) {
                val isDragged = item == dragged
                Box(
                    Modifier
                        .onSizeChanged { heights[item] = it.height }
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragged) offset else 0f }
                        .background(if (isDragged) PrimerTheme.colors.background.muted else PrimerTheme.colors.component.overlayBg),
                ) {
                    row(item) {
                        DragHandle(
                            name = name(item),
                            onStart = { dragged = item },
                            onDrag = { drag(item, it) },
                            onEnd = ::drop,
                            onMove = { by -> move(item, by).also { if (it) onReorder(order) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DragHandle(name: String, onStart: () -> Unit, onDrag: (Float) -> Unit, onEnd: () -> Unit, onMove: (Int) -> Boolean) {
    val haptics = LocalHapticFeedback.current
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    Box(
        Modifier
            .size(44.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        start()
                    },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                ) { change, distance ->
                    change.consume()
                    drag(distance)
                }
            }
            .semantics {
                contentDescription = "Reorder $name"
                customActions = listOf(
                    CustomAccessibilityAction("Move up") { onMove(-1) },
                    CustomAccessibilityAction("Move down") { onMove(1) },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Octicon(Octicons.Grabber16, null, tint = PrimerTheme.colors.foreground.muted) }
}
