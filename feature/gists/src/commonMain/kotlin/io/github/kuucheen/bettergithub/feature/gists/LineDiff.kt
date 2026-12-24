package io.github.kuucheen.bettergithub.feature.gists

import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.FileChange
import kotlin.math.max
import kotlin.math.min

/** A file at one revision. [text] is null when it is binary or too large to be compared. */
internal data class FileVersion(val name: String, val text: String?)

/**
 * Compares two revisions of a gist. GitHub's API only says how many lines changed, so the app finds out itself which.
 * A file that disappeared while a similar one appeared counts as renamed, as in Git.
 */
internal fun compareRevisions(old: List<FileVersion>, new: List<FileVersion>): List<DiffFile> {
    val oldNames = old.associateBy { it.name }
    val newNames = new.associateBy { it.name }
    val removed = old.filter { it.name !in newNames }.toMutableList()
    val changes = new.mapNotNull { file ->
        val before = oldNames[file.name]
        when {
            before == null -> {
                val source = removed.filter { similarity(it.text, file.text) >= RENAME_SIMILARITY }.maxByOrNull { similarity(it.text, file.text) }
                if (source != null) removed -= source
                diffFile(source, file)
            }
            before.text != file.text -> diffFile(before, file)
            // Two binary versions can't be told apart.
            else -> null
        }
    }
    return (changes + removed.map { diffFile(it, null) }).sortedBy { it.path }
}

private const val RENAME_SIMILARITY = 0.5

private fun diffFile(old: FileVersion?, new: FileVersion?): DiffFile {
    val comparable = (old == null || old.text != null) && (new == null || new.text != null)
    val edits = if (comparable) editScript(splitLines(old?.text.orEmpty()), splitLines(new?.text.orEmpty())) else emptyList()
    return DiffFile(
        path = (new ?: old)!!.name,
        previousPath = old?.name?.takeIf { new != null && it != new.name },
        change = when {
            old == null -> FileChange.Added
            new == null -> FileChange.Deleted
            old.name != new.name -> FileChange.Renamed
            else -> FileChange.Modified
        },
        additions = edits.count { it.kind == EditKind.Insert },
        deletions = edits.count { it.kind == EditKind.Delete },
        patch = if (comparable) formatPatch(edits) else null,
    )
}

/** The share of lines two files have in common, from 0 to 1. */
private fun similarity(old: String?, new: String?): Double {
    if (old == null || new == null) return 0.0
    if (old == new) return 1.0
    val oldLines = splitLines(old).filter { it.isNotBlank() }
    val counts = oldLines.groupingBy { it }.eachCount().toMutableMap()
    val newLines = splitLines(new).filter { it.isNotBlank() }
    val common = newLines.count { line ->
        val left = counts[line] ?: 0
        if (left > 0) counts[line] = left - 1
        left > 0
    }
    return common.toDouble() / max(1, max(oldLines.size, newLines.size))
}

internal enum class EditKind { Keep, Delete, Insert }

/** One line of the comparison, still with its line break. */
internal data class Edit(val kind: EditKind, val line: String)

/** Lines keep their break, so that a missing one at the end of the file counts as a difference. */
internal fun splitLines(text: String): List<String> = buildList {
    var start = 0
    while (start < text.length) {
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it + 1 }
        add(text.substring(start, end))
        start = end
    }
}

/** The shortest way from [old] to [new], found with the algorithm of Eugene W. Myers that Git uses too. */
internal fun editScript(old: List<String>, new: List<String>): List<Edit> {
    var prefix = 0
    while (prefix < min(old.size, new.size) && old[prefix] == new[prefix]) prefix++
    var suffix = 0
    while (suffix < min(old.size, new.size) - prefix && old[old.lastIndex - suffix] == new[new.lastIndex - suffix]) suffix++
    val oldMiddle = old.subList(prefix, old.size - suffix)
    val newMiddle = new.subList(prefix, new.size - suffix)
    return old.subList(0, prefix).map { Edit(EditKind.Keep, it) } +
        (shortestEdit(oldMiddle, newMiddle) ?: replaceAll(oldMiddle, newMiddle)) +
        old.subList(old.size - suffix, old.size).map { Edit(EditKind.Keep, it) }
}

private fun replaceAll(old: List<String>, new: List<String>) =
    old.map { Edit(EditKind.Delete, it) } + new.map { Edit(EditKind.Insert, it) }

/** Memory and time grow with the square of the number of changes; files that differ more than this were rewritten. */
private const val MAX_CHANGES = 1_500

private fun shortestEdit(old: List<String>, new: List<String>): List<Edit>? {
    if (old.isEmpty() || new.isEmpty()) return replaceAll(old, new)
    val limit = min(old.size + new.size, MAX_CHANGES)
    // furthest[k + offset] is the furthest position in old that a path on diagonal k = x - y has reached.
    val offset = limit + 1
    val furthest = IntArray(2 * limit + 3)
    val history = mutableListOf<IntArray>()
    for (changes in 0..limit) {
        history += furthest.copyOfRange(offset - changes - 1, offset + changes + 2)
        for (diagonal in -changes..changes step 2) {
            val down = diagonal == -changes || (diagonal != changes && furthest[diagonal - 1 + offset] < furthest[diagonal + 1 + offset])
            var x = if (down) furthest[diagonal + 1 + offset] else furthest[diagonal - 1 + offset] + 1
            var y = x - diagonal
            while (x < old.size && y < new.size && old[x] == new[y]) {
                x++
                y++
            }
            furthest[diagonal + offset] = x
            if (x >= old.size && y >= new.size) return backtrack(old, new, history)
        }
    }
    return null
}

private fun backtrack(old: List<String>, new: List<String>, history: List<IntArray>): List<Edit> {
    val edits = mutableListOf<Edit>()
    var x = old.size
    var y = new.size
    for (changes in history.lastIndex downTo 0) {
        val furthest = history[changes]
        fun at(diagonal: Int) = furthest[diagonal + changes + 1]
        val diagonal = x - y
        val down = diagonal == -changes || (diagonal != changes && at(diagonal - 1) < at(diagonal + 1))
        val previousDiagonal = if (down) diagonal + 1 else diagonal - 1
        val previousX = if (changes == 0) 0 else at(previousDiagonal)
        val previousY = if (changes == 0) 0 else previousX - previousDiagonal
        while (x > previousX && y > previousY) edits += Edit(EditKind.Keep, old[--x]).also { y-- }
        if (changes > 0) edits += if (down) Edit(EditKind.Insert, new[--y]) else Edit(EditKind.Delete, old[--x])
    }
    return edits.asReversed()
}

/** Writes [edits] as hunks of a unified diff with [context] unchanged lines around every change. */
internal fun formatPatch(edits: List<Edit>, context: Int = 3): String {
    val shown = BooleanArray(edits.size)
    edits.forEachIndexed { index, edit ->
        if (edit.kind != EditKind.Keep) for (near in max(0, index - context)..min(edits.lastIndex, index + context)) shown[near] = true
    }
    val output = StringBuilder()
    var oldLine = 1
    var newLine = 1
    var index = 0
    while (index < edits.size) {
        if (!shown[index]) {
            oldLine++
            newLine++
            index++
            continue
        }
        var end = index
        while (end < edits.size && shown[end]) end++
        val hunk = edits.subList(index, end)
        val oldCount = hunk.count { it.kind != EditKind.Insert }
        val newCount = hunk.count { it.kind != EditKind.Delete }
        // A side without lines is numbered by the line before it.
        output.append("@@ -${range(oldLine, oldCount)} +${range(newLine, newCount)} @@\n")
        hunk.forEach { output.appendLine(it) }
        oldLine += oldCount
        newLine += newCount
        index = end
    }
    return output.toString().removeSuffix("\n")
}

private fun range(start: Int, count: Int) = if (count == 1) "$start" else "${if (count == 0) start - 1 else start},$count"

private fun StringBuilder.appendLine(edit: Edit) {
    append(
        when (edit.kind) {
            EditKind.Keep -> ' '
            EditKind.Delete -> '-'
            EditKind.Insert -> '+'
        },
    )
    append(edit.line.removeSuffix("\n")).append('\n')
    if (!edit.line.endsWith('\n')) append("\\ No newline at end of file\n")
}
