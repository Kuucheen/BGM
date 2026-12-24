package io.github.kuucheen.bettergithub.core.code

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

enum class DiffLineKind { Context, Addition, Deletion, Hunk, NoNewline }

enum class DiffSide { Left, Right }

/** One line of a patch. The line numbers are null on the side where the line doesn't exist. */
@Immutable
data class DiffLine(val kind: DiffLineKind, val text: String, val oldLine: Int?, val newLine: Int?)

enum class FileChange { Added, Modified, Deleted, Renamed, Copied, Unchanged }

/** A changed file as listed by GitHub's REST API. [patch] is null for binary and very large files. */
@Immutable
data class DiffFile(
    val path: String,
    val previousPath: String? = null,
    val change: FileChange,
    val additions: Int,
    val deletions: Int,
    val patch: String?,
    val sha: String? = null,
) {
    /** Lives as long as the file, so that its lines are only parsed and highlighted once. */
    internal val state by lazy { DiffFileState(this) }
}

/** The entries of `GET …/pulls/{n}/files`, `GET …/commits/{sha}` and `GET …/compare/{range}`. */
@Serializable
data class DiffFileResponse(
    val sha: String? = null,
    val filename: String,
    val previousFilename: String? = null,
    val status: String,
    val additions: Int = 0,
    val deletions: Int = 0,
    val patch: String? = null,
) {
    fun toDiffFile() = DiffFile(
        path = filename,
        previousPath = previousFilename,
        change = when (status) {
            "added" -> FileChange.Added
            "removed" -> FileChange.Deleted
            "renamed" -> FileChange.Renamed
            "copied" -> FileChange.Copied
            "unchanged" -> FileChange.Unchanged
            else -> FileChange.Modified
        },
        additions = additions,
        deletions = deletions,
        patch = patch,
        sha = sha,
    )
}

/** Lines of one side of a file, for example those that a comment is about. */
@Immutable
data class DiffRange(val side: DiffSide, val startLine: Int, val endLine: Int) {
    constructor(side: DiffSide, line: Int) : this(side, line, line)

    operator fun contains(line: DiffLine): Boolean = line.numberOn(side).let { it != null && it in startLine..endLine }
}

/** The line number on one side, or null if the line doesn't exist there. */
fun DiffLine.numberOn(side: DiffSide): Int? = if (side == DiffSide.Left) oldLine else newLine

/** Whether the patch shows this line, so that something can be displayed below it. */
fun DiffFile.contains(side: DiffSide, line: Int): Boolean = state.lines.any { it.numberOn(side) == line }

/** The text of some lines, as needed for a suggested change. Null if the patch doesn't show all of them. */
fun DiffFile.textOf(range: DiffRange): String? {
    val lines = state.lines.filter { it in range }
    return if (lines.size == range.endLine - range.startLine + 1) lines.joinToString("\n") { it.text } else null
}

/** How a [diffFile] is shown and what can be done with it. */
@Immutable
class DiffFileOptions(
    val collapsed: Boolean = false,
    val onToggleCollapsed: (() -> Unit)? = null,
    /** Shows the "Viewed" checkbox of pull requests. */
    val viewed: Boolean? = null,
    val onViewedChange: ((Boolean) -> Unit)? = null,
    val onOpenFile: (() -> Unit)? = null,
    /** Called with the range the user selected by tapping a line number, or by holding one and dragging to another. */
    val onComment: ((side: DiffSide, startLine: Int, endLine: Int) -> Unit)? = null,
    /** Content below a line, such as review threads. It is only asked for lines in [annotatedLines]. */
    val annotatedLines: Set<Pair<DiffSide, Int>> = emptySet(),
    val annotation: (@Composable (side: DiffSide, line: Int) -> Unit)? = null,
    /** Highlights lines, for example while a comment on them is written. */
    val selectedLines: DiffRange? = null,
    /** Shows the old and the new version side by side. */
    val split: Boolean = false,
)
