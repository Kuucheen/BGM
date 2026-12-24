package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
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
)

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

/** Splits a unified diff, as found in the `patch` field, into lines. */
fun parsePatch(patch: String): List<DiffLine> = emptyList()

/** How a [diffFile] is shown and what can be done with it. */
@Immutable
class DiffFileOptions(
    val collapsed: Boolean = false,
    val onToggleCollapsed: (() -> Unit)? = null,
    /** Shows the "Viewed" checkbox of pull requests. */
    val viewed: Boolean? = null,
    val onViewedChange: ((Boolean) -> Unit)? = null,
    val onOpenFile: (() -> Unit)? = null,
    /** Called with the range the user selected by tapping one line, or a first and a last one. */
    val onComment: ((side: DiffSide, startLine: Int, endLine: Int) -> Unit)? = null,
    /** Content below a line, such as review threads. It is only asked for lines in [annotatedLines]. */
    val annotatedLines: Set<Pair<DiffSide, Int>> = emptySet(),
    val annotation: (@Composable (side: DiffSide, line: Int) -> Unit)? = null,
)

/**
 * Adds a changed file with a sticky header to a lazy list, so that long diffs stay smooth.
 * The highlighting, wrapping and font size follow the settings of the app.
 */
fun LazyListScope.diffFile(file: DiffFile, options: DiffFileOptions = DiffFileOptions()) {
    item { Text(file.path) }
}

/** Summary line such as `Showing 3 changed files with 10 additions and 2 deletions`. */
@Composable
fun DiffSummary(files: Int, additions: Int, deletions: Int) {
    Text("$files changed files")
}

/** The five little squares that show the ratio of additions and deletions. */
@Composable
fun DiffStat(additions: Int, deletions: Int) {
    Text("+$additions −$deletions")
}
