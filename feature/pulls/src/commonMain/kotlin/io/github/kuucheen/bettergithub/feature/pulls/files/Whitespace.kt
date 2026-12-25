package io.github.kuucheen.bettergithub.feature.pulls.files

import io.github.kuucheen.bettergithub.core.code.DiffFile
import kotlinx.coroutines.flow.drop

/**
 * The same file without changes that only concern whitespace, like `?w=1` on github.com. The API has no such option, so
 * deleted and added lines that only differ in whitespace are turned into unchanged ones. Files that don't change otherwise
 * end up without additions and deletions.
 */
fun DiffFile.withoutWhitespaceChanges(): DiffFile {
    val patch = patch ?: return this
    val result = StringBuilder()
    val deleted = mutableListOf<String>()
    val added = mutableListOf<String>()
    var additions = 0
    var deletions = 0
    fun flush() {
        val same = commonLines(deleted, added)
        var oldIndex = 0
        var newIndex = 0
        (same + (deleted.size to added.size)).forEach { (old, new) ->
            while (oldIndex < old) result.appendLine("-${deleted[oldIndex++]}").also { deletions++ }
            while (newIndex < new) result.appendLine("+${added[newIndex++]}").also { additions++ }
            if (old < deleted.size) result.appendLine(" ${added[newIndex++]}").also { oldIndex++ }
        }
        deleted.clear()
        added.clear()
    }
    patch.lineSequence().forEach { line ->
        when {
            line.startsWith("-") -> deleted += line.drop(1)
            line.startsWith("+") -> added += line.drop(1)
            // The note about a missing line break belongs to the line above, between the deleted and added ones.
            line.startsWith("\\") && deleted.isNotEmpty() && added.isEmpty() -> Unit
            else -> {
                flush()
                result.appendLine(line)
            }
        }
    }
    flush()
    if (additions == this.additions && deletions == this.deletions) return this
    return copy(patch = result.toString().trimEnd('\n'), additions = additions, deletions = deletions)
}

/** Pairs of positions of lines that are the same apart from whitespace, in order: the longest common subsequence. */
private fun commonLines(old: List<String>, new: List<String>): List<Pair<Int, Int>> {
    // Comparing huge blocks takes too long, and there whitespace is rarely the only difference.
    if (old.isEmpty() || new.isEmpty() || old.size.toLong() * new.size > MAX_COMPARISONS) return emptyList()
    val oldKeys = old.map(::withoutSpaces)
    val newKeys = new.map(::withoutSpaces)
    val lengths = Array(old.size + 1) { IntArray(new.size + 1) }
    for (i in old.indices.reversed()) {
        for (j in new.indices.reversed()) {
            lengths[i][j] = if (oldKeys[i] == newKeys[j]) lengths[i + 1][j + 1] + 1 else maxOf(lengths[i + 1][j], lengths[i][j + 1])
        }
    }
    val pairs = mutableListOf<Pair<Int, Int>>()
    var i = 0
    var j = 0
    while (i < old.size && j < new.size) {
        when {
            oldKeys[i] == newKeys[j] -> pairs += i++ to j++
            lengths[i + 1][j] >= lengths[i][j + 1] -> i++
            else -> j++
        }
    }
    return pairs
}

private fun withoutSpaces(line: String) = line.filterNot { it.isWhitespace() }

private const val MAX_COMPARISONS = 1_000_000L
