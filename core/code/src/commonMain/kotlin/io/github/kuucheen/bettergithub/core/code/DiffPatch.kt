package io.github.kuucheen.bettergithub.core.code

private val hunkHeader = Regex("""^@@+ -(\d+)(?:,(\d+))? .*?\+(\d+)(?:,(\d+))? @@+""")

/**
 * Splits a unified diff, as found in the `patch` field, into lines. Their text doesn't include the `+`, `-` or space in front.
 * Headers of files in front of the first hunk are left out.
 */
fun parsePatch(patch: String): List<DiffLine> = PatchReader().read(patch)

private class PatchReader {
    private val lines = ArrayList<DiffLine>()
    private var oldLine = 1
    private var newLine = 1

    /** How many lines of the current hunk are still to come. A deleted line `-- foo` looks like a header otherwise. */
    private var oldLeft = 0
    private var newLeft = 0

    fun read(patch: String): List<DiffLine> {
        var start = 0
        while (start <= patch.length) {
            val end = patch.indexOf('\n', start).let { if (it < 0) patch.length else it }
            val isLast = end == patch.length
            if (!isLast || end > start) readLine(patch.substring(start, end).removeSuffix("\r"))
            start = end + 1
        }
        return lines
    }

    private fun readLine(line: String) {
        val isInHunk = oldLeft > 0 || newLeft > 0
        when {
            line.startsWith("@@") && !(isInHunk && hunkHeader.find(line) == null) -> readHunkHeader(line)
            line.startsWith("\\") -> if (lines.isNotEmpty()) lines += DiffLine(DiffLineKind.NoNewline, line.drop(1).trim(), null, null)
            !isInHunk -> Unit
            line.startsWith("+") -> addAddition(line.drop(1))
            line.startsWith("-") -> addDeletion(line.drop(1))
            // Some tools remove the space in front of empty lines.
            else -> addContext(line.removePrefix(" "))
        }
    }

    private fun readHunkHeader(line: String) {
        val numbers = hunkHeader.find(line)?.groupValues
        oldLine = numbers?.get(1)?.toIntOrNull() ?: oldLine
        newLine = numbers?.get(3)?.toIntOrNull() ?: newLine
        oldLeft = if (numbers == null) Int.MAX_VALUE else numbers[2].toIntOrNull() ?: 1
        newLeft = if (numbers == null) Int.MAX_VALUE else numbers[4].toIntOrNull() ?: 1
        lines += DiffLine(DiffLineKind.Hunk, line, null, null)
    }

    private fun addAddition(text: String) {
        lines += DiffLine(DiffLineKind.Addition, text, null, newLine++)
        newLeft--
    }

    private fun addDeletion(text: String) {
        lines += DiffLine(DiffLineKind.Deletion, text, oldLine++, null)
        oldLeft--
    }

    private fun addContext(text: String) {
        lines += DiffLine(DiffLineKind.Context, text, oldLine++, newLine++)
        oldLeft--
        newLeft--
    }
}

/** Two lines next to each other, as indexes into the lines of a patch. Hunk headers have the same index on both sides. */
internal data class SplitRow(val left: Int?, val right: Int?)

/** Puts deleted lines next to the added ones that replace them. */
internal fun splitRows(lines: List<DiffLine>): List<SplitRow> {
    val rows = ArrayList<SplitRow>(lines.size)
    var index = 0
    while (index < lines.size) {
        if (!lines[index].isChange) {
            rows += SplitRow(index, index)
            index++
            continue
        }
        val block = changeAt(lines, index)
        repeat(maxOf(block.deletions.size, block.additions.size)) {
            rows += SplitRow(block.deletions.getOrNull(it), block.additions.getOrNull(it))
        }
        if (block.oldNote != null || block.newNote != null) rows += SplitRow(block.oldNote, block.newNote)
        index = block.end
    }
    return rows
}

internal val DiffLine.isChange get() = kind == DiffLineKind.Addition || kind == DiffLineKind.Deletion

/** Deleted lines and the added ones behind them, as indexes. The notes are about missing line breaks at the end of the file. */
internal class ChangeBlock(val deletions: List<Int>, val additions: List<Int>, val oldNote: Int?, val newNote: Int?, val end: Int)

internal fun changeAt(lines: List<DiffLine>, start: Int): ChangeBlock {
    val deletions = ArrayList<Int>()
    val additions = ArrayList<Int>()
    var oldNote: Int? = null
    var newNote: Int? = null
    var index = start
    while (index < lines.size) {
        when (lines[index].kind) {
            DiffLineKind.Deletion -> if (additions.isEmpty()) deletions += index else break
            DiffLineKind.Addition -> additions += index
            DiffLineKind.NoNewline -> if (additions.isEmpty()) oldNote = index else newNote = index
            else -> break
        }
        index++
    }
    return ChangeBlock(deletions, additions, oldNote, newNote, index)
}
