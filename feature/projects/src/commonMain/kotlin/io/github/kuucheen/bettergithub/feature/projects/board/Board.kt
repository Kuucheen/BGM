package io.github.kuucheen.bettergithub.feature.projects.board

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.round
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.view.BoardColumn
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Everything that can be done on a board. Null where the user may not change the project. */
internal class BoardActions(
    val onOpen: (ProjectItem) -> Unit,
    val onDrop: ((ProjectItem, BoardColumn, ItemGroup, beforeId: String?) -> Unit)?,
    val onMenu: ((ProjectItem) -> Unit)?,
    val onAdd: ((BoardColumn) -> Unit)?,
)

private val MaxColumnWidth = 320.dp
private const val COLUMN_WIDTH_FRACTION = 0.86f

/** Columns side by side, one of which fills most of a phone. Cards can be dragged after a long press. */
@Composable
internal fun Board(content: ViewContent, viewId: String, isSorted: Boolean, actions: BoardActions, modifier: Modifier = Modifier) {
    val row = rememberSaveable(viewId, saver = LazyListState.Saver) { LazyListState() }
    var collapsed by rememberSaveable(viewId) { mutableStateOf(emptyList<String>()) }
    val drag = remember(viewId) { BoardDrag() }
    val lists = remember(viewId) { mutableMapOf<String, LazyListState>() }
    val fields = remember(content) { content.cardFields() }
    var board by remember { mutableStateOf<LayoutCoordinates?>(null) }
    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned { board = it }.cardDragging(drag, content, actions),
    ) {
        val columnWidth = min(maxWidth * COLUMN_WIDTH_FRACTION, MaxColumnWidth)
        AutoScroll(drag, row, lists, IntSize(constraints.maxWidth, constraints.maxHeight))
        LazyRow(
            Modifier.fillMaxSize(),
            row,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
        ) {
            items(content.columns, key = { it.group.key }) { column ->
                val key = column.group.key
                DisposableEffect(key) { onDispose { drag.columns -= key } }
                val placed = Modifier.padding(vertical = 12.dp).onGloballyPositioned { coordinates ->
                    board?.takeIf { it.isAttached }?.let { drag.columns[key] = it.localBoundingBoxOf(coordinates) }
                }
                if (key in collapsed) {
                    CollapsedColumn(column, placed) { collapsed = collapsed - key }
                } else {
                    BoardColumnView(
                        column = column,
                        content = content,
                        fields = fields,
                        list = lists.getOrPut(key) { LazyListState() },
                        drag = drag,
                        board = { board },
                        isSorted = isSorted,
                        actions = actions,
                        onCollapse = { collapsed = collapsed + key },
                        modifier = placed.width(columnWidth),
                    )
                }
            }
        }
        drag.card?.let { DraggedCard(it, fields, drag) }
    }
}

@Composable
private fun Modifier.cardDragging(drag: BoardDrag, content: ViewContent, actions: BoardActions): Modifier {
    if (actions.onDrop == null) return this
    val current by rememberUpdatedState(content to actions)
    val haptics = LocalHapticFeedback.current
    return pointerInput(drag) {
        detectDragAfterLongPress(
            onStart = { position ->
                val place = drag.cardAt(position)?.takeIf { it.item.kind != ItemKind.Redacted }
                if (place != null) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.start(place, position)
                }
                place != null
            },
            onMove = { drag.move(it, viewConfiguration.touchSlop) },
            onEnd = {
                val (columns, callbacks) = current.first.columns to current.second
                val item = drag.card?.item
                val target = drag.target
                val moved = drag.hasMoved
                drag.stop()
                val column = columns.firstOrNull { it.group.key == target?.column }
                if (item != null && !moved) {
                    callbacks.onMenu?.invoke(item)
                } else if (item != null && column != null && target != null) {
                    val lane = column.lanes.firstOrNull { it.key == target.lane } ?: column.lanes.firstOrNull() ?: column.group
                    callbacks.onDrop?.invoke(item, column, lane, target.beforeId)
                }
            },
            onCancel = drag::stop,
        )
    }
}

@Composable
private fun DraggedCard(place: CardPlace, fields: List<ProjectField>, drag: BoardDrag) {
    val width = with(LocalDensity.current) { place.bounds.width.toDp() }
    BoardCard(
        place.item,
        fields,
        Modifier.offset { drag.cardPosition.round() }.width(width).graphicsLayer {
            rotationZ = DRAG_ROTATION
            shadowElevation = 12.dp.toPx()
            shape = PrimerShape
        },
    )
}

private const val DRAG_ROTATION = 2f
private const val PAGE_PAUSE_MILLIS = 350L

/** Scrolls while a card is held near an edge: column by column sideways, smoothly up and down. */
@Composable
private fun AutoScroll(drag: BoardDrag, row: LazyListState, lists: Map<String, LazyListState>, size: IntSize) {
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val step = with(LocalDensity.current) { 10.dp.toPx() }
    val isDragging = drag.card != null
    LaunchedEffect(isDragging, size) {
        if (!isDragging) return@LaunchedEffect
        launch {
            snapshotFlow { directionAt(drag.finger.x, size.width.toFloat(), edge) }.collectLatest { direction ->
                while (direction < 0 && row.canScrollBackward || direction > 0 && row.canScrollForward) {
                    delay(PAGE_PAUSE_MILLIS)
                    row.animateScrollToItem((row.firstVisibleItemIndex + direction).coerceAtLeast(0))
                    drag.updateTarget()
                }
            }
        }
        snapshotFlow { directionAt(drag.finger.y, size.height.toFloat(), edge) }.collectLatest { direction ->
            while (direction != 0) {
                withInfiniteAnimationFrameNanos { }
                val list = drag.target?.column?.let(lists::get)
                if (list?.scrollBy(direction * step) == 0f) break
                drag.updateTarget()
            }
        }
    }
}

private fun directionAt(position: Float, length: Float, edge: Float): Int = when {
    position < edge -> -1
    position > length - edge -> 1
    else -> 0
}
