package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the rows of one file in a diff share. */
internal class DiffFileState(private val file: DiffFile) {
    /** Tells files apart in lists that show different versions of the same file. */
    val id = nextId++

    val lines: List<DiffLine> = file.patch?.let(::parsePatch).orEmpty()
    val splitRows: List<SplitRow> by lazy(LazyThreadSafetyMode.NONE) { splitRows(lines) }

    /** The width of the longest line in characters. */
    val columns: Int = lines.maxOfOrNull { it.columns() } ?: 0

    /** The number of digits of the largest line number. */
    val digits: Int = maxOf(2, lines.maxOfOrNull { maxOf(it.oldLine ?: 0, it.newLine ?: 0) }.toString().length)

    val hasBothSides: Boolean = file.change != FileChange.Added && file.change != FileChange.Deleted

    val scroll = ScrollState(0)
    val selection = LineSelection(lines)

    var highlighting: DiffHighlighting? by mutableStateOf(null)
        private set

    suspend fun highlight() {
        if (highlighting == null) highlighting = withContext(Dispatchers.Default) { highlightDiff(file.path, lines) }
    }

    private fun DiffLine.columns(): Int = when {
        kind == DiffLineKind.Hunk -> 0
        text.length > MAX_ROW_LENGTH -> columnsOf(text, 0, MAX_ROW_LENGTH) + HIDDEN_NOTE_COLUMNS
        else -> columnsOf(text, 0, text.length)
    }

    private companion object {
        /** Space for a note about the rest of a very long line. */
        const val HIDDEN_NOTE_COLUMNS = 32
        var nextId = 0L
    }
}

/** Selects lines by holding a line number and dragging to another one. */
internal class LineSelection(private val lines: List<DiffLine>) {
    /** A line number on screen. The side is only set where both versions are next to each other. */
    data class Cell(val index: Int, val side: DiffSide?)

    private val positions = HashMap<Cell, LayoutCoordinates>()
    private var start: Cell? by mutableStateOf(null)
    private var end: Int by mutableStateOf(0)

    fun onPlaced(cell: Cell, coordinates: LayoutCoordinates) {
        positions[cell] = coordinates
    }

    fun onRemoved(cell: Cell) {
        positions -= cell
    }

    fun contains(index: Int, side: DiffSide?): Boolean {
        val start = start ?: return false
        return start.side == side && index in minOf(start.index, end)..maxOf(start.index, end)
    }

    fun begin(cell: Cell) {
        start = cell
        end = cell.index
    }

    /** Extends the selection to the line at a [position] that is relative to the first line. */
    fun dragTo(position: Offset) {
        val start = start ?: return
        val origin = positions[start]?.takeIf { it.isAttached } ?: return
        val target = positions.entries.firstOrNull { (cell, coordinates) ->
            cell.side == start.side && coordinates.isAttached &&
                coordinates.localPositionOf(origin, position).y.let { it >= 0 && it < coordinates.size.height }
        }
        if (target != null && isSameHunk(start.index, target.key.index)) end = target.key.index
    }

    /** GitHub only accepts comments on lines of one hunk. */
    private fun isSameHunk(first: Int, second: Int): Boolean =
        (minOf(first, second)..maxOf(first, second)).none { lines[it].kind == DiffLineKind.Hunk }

    fun finish(): DiffRange? {
        val start = start ?: return null
        this.start = null
        return commentRange(lines, minOf(start.index, end)..maxOf(start.index, end), start.side)
    }

    fun cancel() {
        start = null
    }
}

/** The lines a comment on the rows [indexes] is about. It belongs to the new version unless all of them were deleted. */
internal fun commentRange(lines: List<DiffLine>, indexes: IntRange, side: DiffSide? = null): DiffRange? {
    val selected = indexes.map(lines::get)
    val commentSide = side ?: if (selected.any { it.newLine != null }) DiffSide.Right else DiffSide.Left
    val numbers = selected.mapNotNull { it.numberOn(commentSide) }
    return if (numbers.isEmpty()) null else DiffRange(commentSide, numbers.first(), numbers.last())
}
