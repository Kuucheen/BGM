package io.github.kuucheen.bettergithub.feature.projects.board

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import kotlinx.coroutines.withTimeoutOrNull

/** Where a dragged card would land. */
internal data class DropTarget(val column: String, val lane: String, val beforeId: String?)

/** Where a card is on screen, relative to the board. */
internal class CardPlace(val column: String, val lane: String, val item: ProjectItem, val bounds: Rect)

/**
 * The card being dragged across a board.
 *
 * The board itself watches the finger instead of the cards, because the card a drag started on leaves the screen, and with
 * it its gestures, as soon as the board scrolls to another column.
 */
@Stable
internal class BoardDrag {
    var card by mutableStateOf<CardPlace?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set
    var target by mutableStateOf<DropTarget?>(null)
        private set
    private var start = Offset.Zero

    /** Everything on screen, kept up to date by columns and cards as they move. */
    val cards = mutableMapOf<String, CardPlace>()
    val columns = mutableMapOf<String, Rect>()

    /** The top left corner of the dragged card. */
    val cardPosition: Offset get() = card?.let { it.bounds.topLeft + finger - start } ?: Offset.Zero

    /** Whether the finger moved since the card was picked up. */
    var hasMoved = false
        private set

    fun cardAt(position: Offset): CardPlace? = cards.values.firstOrNull { it.bounds.contains(position) }

    fun start(place: CardPlace, position: Offset) {
        card = place
        start = position
        finger = position
        hasMoved = false
        updateTarget()
    }

    fun move(position: Offset, slop: Float) {
        if ((position - start).getDistance() > slop) hasMoved = true
        finger = position
        updateTarget()
    }

    fun stop() {
        card = null
        target = null
    }

    /** Also has to be called when the board scrolls below the finger. */
    fun updateTarget() {
        val dragged = card ?: return
        val column = columns.entries.firstOrNull { finger.x in it.value.left..it.value.right }?.key ?: return
        target = dropTarget(column, cards.values.filter { it.column == column && it.item.id != dragged.item.id }, finger.y, target)
    }
}

/** The place in [column] at the height [y], between its visible [cards]. */
internal fun dropTarget(column: String, cards: List<CardPlace>, y: Float, previous: DropTarget?): DropTarget {
    val sorted = cards.sortedBy { it.bounds.top }
    val next = sorted.firstOrNull { it.bounds.center.y > y }
    val last = sorted.lastOrNull()
    return when {
        next != null -> DropTarget(column, next.lane, next.item.id)
        last != null -> DropTarget(column, last.lane, null)
        else -> DropTarget(column, previous?.lane.orEmpty(), null)
    }
}

/** Reports a long press and everything the finger does afterwards. Nothing below scrolls or gets clicked during that time. */
internal suspend fun PointerInputScope.detectDragAfterLongPress(
    onStart: (Offset) -> Boolean,
    onMove: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val isLongPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitEndOfPress(down) } == null
    if (!isLongPress || !onStart(down.position)) return@awaitEachGesture
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        change?.consume()
        when {
            change == null -> return@awaitEachGesture onCancel()
            !change.pressed -> return@awaitEachGesture onEnd()
            else -> onMove(change.position)
        }
    }
}

/** Returns when the finger was lifted, moved, or used for something else, such as scrolling. */
private suspend fun AwaitPointerEventScope.awaitEndOfPress(down: PointerInputChange) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        // Clickable cards consume the first touch, which says nothing about scrolling.
        val isScrolling = change.isConsumed && change.positionChangedIgnoreConsumed()
        val isTooFar = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
        if (!change.pressed || isScrolling || isTooFar || event.changes.size > 1) return
    }
}
