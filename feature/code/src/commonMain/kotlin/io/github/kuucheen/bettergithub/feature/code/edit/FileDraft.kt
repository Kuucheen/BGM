package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import io.github.kuucheen.bettergithub.feature.code.file.FileContent
import io.github.kuucheen.bettergithub.feature.code.push.FileEdit

/** Text from last time. [basedOn] is the hash of the version it was written for, [path] the name of a file that is new. */
class SavedText(val text: String, val basedOn: String? = null, val path: String? = null)

/** What is being edited. Lives in the view model, so that nothing is lost when the screen is recreated. */
@Stable
class FileDraft(
    /** The file on GitHub. A new file has no [FileContent]. */
    val file: FileContent?,
    val branch: String?,
    val originalPath: String,
    private val format: TextFormat,
    restored: SavedText? = null,
) {
    val originalText: String get() = format.text
    val text = TextFieldState(restored?.text ?: originalText, TextRange.Zero)
    val history = EditHistory(EditorState(restored?.text ?: originalText, TextRange.Zero))
    var path by mutableStateOf(restored?.path ?: originalPath)

    /** The hash of the version of the file that the text was written for. */
    var basedOn: String? = if (restored != null) restored.basedOn else file?.blob
        private set

    /** True until the user decides what to do with changes from last time. */
    var wasRestored by mutableStateOf(restored != null)

    /** True if the restored text was written for an older version of the file. */
    val isOutdated: Boolean get() = basedOn != file?.blob

    val isNew: Boolean get() = file == null
    val name: String get() = path.substringAfterLast('/')
    val currentText: String get() = text.text.toString()

    /** A file whose name really starts or ends with a space keeps it. */
    private val typedPath: String get() = if (path == originalPath) path else path.trim()

    fun toEdit() = FileEdit(
        path = typedPath,
        content = format.apply(currentText).encodeToByteArray(),
        previousPath = if (isNew) null else originalPath,
        basedOn = file?.blob,
    )

    /** Why the change can't be committed yet, or null when it can. */
    fun problem(): String? {
        val path = typedPath
        return when {
            path.isEmpty() || path.endsWith('/') -> "Name your file…"
            path.split('/').any { it.isEmpty() || it == "." || it == ".." || it.equals(".git", ignoreCase = true) } ->
                "This path isn't valid"
            !isNew && path == originalPath && currentText == originalText -> "There are no changes yet"
            else -> null
        }
    }

    fun record() = history.record(EditorState(currentText, text.selection))

    fun undo() {
        record()
        history.undo()?.let(::show)
    }

    fun redo() {
        record()
        history.redo()?.let(::show)
    }

    fun discardRestored() {
        wasRestored = false
        basedOn = file?.blob
        show(EditorState(originalText, TextRange.Zero))
        record()
    }

    /** Puts [symbol] in place of the selection, as if it was typed. */
    fun insert(symbol: String) {
        record()
        text.edit {
            val start = selection.min
            replace(start, selection.max, symbol)
            selection = TextRange(start + symbol.length)
        }
        record()
    }

    fun moveCursor(direction: CursorDirection) = text.edit {
        selection = TextRange(direction.move(toString(), selection.end))
    }

    private fun show(state: EditorState) = text.edit {
        replace(0, length, state.text)
        selection = state.selection
    }
}

enum class CursorDirection {
    Left, Right, Up, Down;

    /** The position after moving from [position] through [text]. Up and down keep the column. */
    fun move(text: String, position: Int): Int {
        val lineStart = text.lastIndexOf('\n', position - 1) + 1
        val lineEnd = text.indexOf('\n', position).let { if (it < 0) text.length else it }
        return when (this) {
            Left -> if (text.hasPairAt(position - 2)) position - 2 else (position - 1).coerceAtLeast(0)
            Right -> if (text.hasPairAt(position)) position + 2 else (position + 1).coerceAtMost(text.length)
            Up -> if (lineStart == 0) 0 else {
                val previousStart = text.lastIndexOf('\n', lineStart - 2) + 1
                (previousStart + position - lineStart).coerceAtMost(lineStart - 1)
            }
            Down -> if (lineEnd == text.length) text.length else {
                val nextEnd = text.indexOf('\n', lineEnd + 1).let { if (it < 0) text.length else it }
                (lineEnd + 1 + position - lineStart).coerceAtMost(nextEnd)
            }
        }
    }
}

/** Emoji and some other characters take up two places. The cursor must not end up between them. */
private fun String.hasPairAt(index: Int) = index >= 0 && index + 1 < length && this[index].isHighSurrogate() && this[index + 1].isLowSurrogate()

/** What the tab key inserts: whatever the file already uses. */
fun indentationOf(text: String): String {
    val indented = text.lineSequence().filter { it.startsWith(' ') || it.startsWith('\t') }.take(200).toList()
    if (indented.count { it.startsWith('\t') } * 2 > indented.size) return "\t"
    // Lines of block comments often start with a single space.
    val narrowest = indented.map { line -> line.takeWhile { it == ' ' }.length }.filter { it > 1 }.minOrNull() ?: return "    "
    return " ".repeat(narrowest.coerceAtMost(8))
}
