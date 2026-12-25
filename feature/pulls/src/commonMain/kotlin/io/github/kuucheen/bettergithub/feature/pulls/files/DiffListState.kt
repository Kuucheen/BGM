package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.numberOn
import io.github.kuucheen.bettergithub.core.code.parsePatch
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadPlacement

/** Bigger diffs start folded, as on github.com. */
private const val MANY_CHANGES = 600

/** Which files are folded, and where everything is in the list, for jumping around in it. */
@Stable
class DiffListState(val list: LazyListState) {
    private var folded by mutableStateOf(emptyMap<String, Boolean>())
    private val files = mutableListOf<Entry>()

    private class Entry(val file: DiffFile, val index: Int, val threads: ThreadPlacement, val isFolded: Boolean, val end: Int)

    fun isFolded(file: DiffFile, isViewed: Boolean): Boolean =
        folded[file.path] ?: (isViewed || file.additions + file.deletions > MANY_CHANGES)

    fun setFolded(paths: List<String>, value: Boolean) {
        folded = folded + paths.associateWith { value }
    }

    /** Has to be called before [add] each time the list is put together. */
    fun clear() = files.clear()

    /** Notes that [file] takes the entries of the list from [start] until [end]. */
    fun add(file: DiffFile, start: Int, end: Int, threads: ThreadPlacement, isFolded: Boolean) {
        files += Entry(file, start, threads, isFolded, end)
    }

    suspend fun scrollToFile(path: String) {
        files.firstOrNull { it.file.path == path }?.let { list.scrollToItem(it.index) }
    }

    /** Goes to the file after the one at the top of the screen. */
    suspend fun scrollToNextFile() {
        files.firstOrNull { it.index > list.firstVisibleItemIndex }?.let { list.scrollToItem(it.index) }
    }

    suspend fun scrollToPreviousFile() {
        val isInsideFile = files.any { it.index == list.firstVisibleItemIndex } && list.firstVisibleItemScrollOffset == 0
        val before = if (isInsideFile) list.firstVisibleItemIndex else list.firstVisibleItemIndex + 1
        files.lastOrNull { it.index < before }?.let { list.scrollToItem(it.index) }
    }

    /** Goes to the next line with a conversation, and from the last one back to the first. */
    suspend fun scrollToNextThread(viewportOffset: Int) {
        val positions = files.flatMap { it.threadPositions() }.sorted()
        val target = positions.firstOrNull { it > list.firstVisibleItemIndex + 1 } ?: positions.firstOrNull() ?: return
        list.scrollToItem(target, -viewportOffset)
    }

    private fun Entry.threadPositions(): List<Int> {
        val below = if (threads.belowFile.isEmpty()) emptyList() else listOf(end)
        val patch = file.patch
        if (isFolded || patch == null || threads.atLines.isEmpty()) return below
        return parsePatch(patch).mapIndexedNotNull { line, diffLine ->
            (index + 1 + line).takeIf { threads.atLines.keys.any { (side, number) -> diffLine.numberOn(side) == number } }
        } + below
    }
}

@Composable
fun rememberDiffListState(): DiffListState {
    val list = rememberLazyListState()
    return remember(list) { DiffListState(list) }
}
