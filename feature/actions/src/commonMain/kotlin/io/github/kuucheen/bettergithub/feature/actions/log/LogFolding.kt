package io.github.kuucheen.bettergithub.feature.actions.log

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The log of a step on screen, where groups are closed until somebody opens them. */
@Stable
class FoldedLog(val section: LogSection) {
    private var openGroups by mutableStateOf(emptySet<Int>())

    /** The lines that are not hidden inside of a closed group. */
    val visible: IntArray by derivedStateOf { visibleLines(section, openGroups) }

    val firstError: Int? by lazy { (0 until section.lineCount).firstOrNull { section.kind(it) == LineKind.Error } }

    fun isOpen(group: Int): Boolean = group in openGroups

    fun toggle(group: Int) {
        openGroups = if (group in openGroups) openGroups - group else openGroups + group
    }

    /** Makes sure that [line] can be seen, and returns its position among the visible ones. */
    fun reveal(line: Int): Int {
        groupOf(section, line)?.let { openGroups = openGroups + it }
        return visible.asList().binarySearch(line).coerceAtLeast(0)
    }
}

/** Leaves out the contents of closed groups and the markers for the end of a group. */
fun visibleLines(section: LogSection, openGroups: Set<Int>): IntArray {
    val visible = IntArray(section.lineCount)
    var count = 0
    var isHidden = false
    for (line in 0 until section.lineCount) {
        when (section.kind(line)) {
            LineKind.Group -> {
                isHidden = line !in openGroups
                visible[count++] = line
            }
            LineKind.EndGroup -> isHidden = false
            else -> if (!isHidden) visible[count++] = line
        }
    }
    return visible.copyOf(count)
}

/** The line with the title of the group that [line] is in. */
fun groupOf(section: LogSection, line: Int): Int? {
    for (index in line - 1 downTo 0) {
        when (section.kind(index)) {
            LineKind.Group -> return index
            LineKind.EndGroup -> return null
            else -> Unit
        }
    }
    return null
}
