package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How narrow and how wide each column can sensibly be, in pixels. */
internal data class ColumnNeeds(val least: List<Int>, val most: List<Int>) {
    fun merge(other: ColumnNeeds) = ColumnNeeds(least.zip(other.least, ::maxOf), most.zip(other.most, ::maxOf))

    /**
     * Chooses the widths like browsers do: text stays on one line if everything fits, otherwise long columns wrap. If even
     * that is too wide, the table scrolls, and columns get up to [comfortable] pixels.
     */
    fun widths(available: Int, comfortable: Int): List<Int> {
        if (most.sum() <= available) return most
        val smallest = least.zip(most) { least, most -> minOf(most, maxOf(least, comfortable / 2)) }
        val rest = available - smallest.sum()
        if (rest < 0) return least.zip(most) { least, most -> minOf(most, maxOf(least, comfortable)) }
        val wanted = most.zip(smallest) { most, smallest -> most - smallest }
        val total = wanted.sumOf { it.toLong() }.coerceAtLeast(1)
        return smallest.zip(wanted) { width, more -> width + (rest * more.toLong() / total).toInt() }
    }

    companion object {
        fun none(columns: Int) = List(columns) { 0 }.let { ColumnNeeds(it, it) }
    }
}

/** What the separately drawn parts of a long table have in common. */
internal class TableState(columns: Int) {
    val scroll = ScrollState(0)
    var needs by mutableStateOf(ColumnNeeds.none(columns))
        private set

    fun include(needs: ColumnNeeds) {
        val merged = this.needs.merge(needs)
        if (merged != this.needs) this.needs = merged
    }
}
