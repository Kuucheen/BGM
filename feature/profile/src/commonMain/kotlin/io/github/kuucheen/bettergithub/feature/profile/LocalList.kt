package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.network.Page
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** How much of a [LocalList] has been loaded. */
data class LoadProgress(val loaded: Int, val total: Int?)

/**
 * Makes lists searchable that GitHub itself can only return in one order and without filters, such as stars.
 *
 * It loads them page by page, keeps everything in memory and filters it on the device. [load] gets a null cursor for
 * the first page.
 */
class LocalList<T : Any>(private val load: suspend (cursor: String?) -> Page<T>) {
    /** Removed ones stay as null, because pages start at a position in this list. */
    private val items = mutableListOf<T?>()
    private var cursor: String? = null
    private var isComplete = false
    private var keepOnce = false

    private val _progress = MutableStateFlow(LoadProgress(0, null))
    val progress: StateFlow<LoadProgress> = _progress.asStateFlow()

    /** Lets the next first page use what is in memory. Call it when a filter changes, but not to refresh. */
    fun keepLoaded() {
        keepOnce = true
    }

    fun update(change: (T) -> T) {
        items.indices.forEach { index -> items[index] = items[index]?.let(change) }
    }

    /** Leaves out what [matches], for example because the user just removed it. */
    fun remove(matches: (T) -> Boolean) {
        var count = 0
        items.indices.filter { index -> items[index]?.let(matches) == true }.forEach { index ->
            items[index] = null
            count++
        }
        _progress.update { it.copy(total = it.total?.minus(count)) }
    }

    /**
     * Finds the entries that [matches] accepts, starting at [position], which is null or the last page's cursor.
     * With [order] the whole list has to be loaded first.
     */
    suspend fun page(position: String?, order: Comparator<T>? = null, matches: (T) -> Boolean = { true }): Page<T> {
        if (position == null && !keepOnce) clear()
        keepOnce = false
        if (order != null) {
            while (!isComplete) loadNext()
            return Page(items.filterNotNull().filter(matches).sortedWith(order), null)
        }
        val found = mutableListOf<T>()
        var index = position?.toInt() ?: 0
        while (found.size < PAGE_SIZE) {
            if (index < items.size) {
                items[index++]?.takeIf(matches)?.let(found::add)
            } else if (isComplete || found.isNotEmpty()) {
                // Matches appear as soon as there are any, instead of after searching thousands of entries for a full page.
                break
            } else {
                loadNext()
            }
        }
        return Page(found, index.toString().takeIf { index < items.size || !isComplete })
    }

    private suspend fun loadNext() {
        val page = load(cursor)
        items += page.items
        cursor = page.nextCursor
        isComplete = page.nextCursor == null
        _progress.value = LoadProgress(items.size, page.totalCount ?: _progress.value.total)
    }

    private fun clear() {
        items.clear()
        cursor = null
        isComplete = false
        _progress.value = LoadProgress(0, _progress.value.total)
    }

    companion object {
        private const val PAGE_SIZE = 30

        /** The first page should appear quickly, later ones are usually needed to find something. */
        fun sizeOfPage(cursor: String?): Int = if (cursor == null) PAGE_SIZE else 100
    }
}
