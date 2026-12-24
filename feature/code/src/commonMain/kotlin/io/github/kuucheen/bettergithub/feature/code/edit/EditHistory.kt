package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

/** The text of an editor at one moment. */
data class EditorState(val text: String, val selection: TextRange)

/** So much text is kept for undoing, all versions together. */
private const val MOST_CHARACTERS = 8_000_000

/** Remembers versions of a text. Compose forgets its own history whenever the app changes the text, as the symbol keys do. */
class EditHistory(initial: EditorState) {
    private val past = ArrayDeque<EditorState>()
    private val future = ArrayDeque<EditorState>()
    private var current = initial

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    fun record(state: EditorState) {
        if (state.text != current.text) {
            past.addLast(current)
            future.clear()
            while (past.size > 1 && past.sumOf { it.text.length } > MOST_CHARACTERS) past.removeFirst()
        }
        current = state
        updateButtons()
    }

    /** The version before, or null if there is none. */
    fun undo(): EditorState? = move(past, future)

    fun redo(): EditorState? = move(future, past)

    private fun move(from: ArrayDeque<EditorState>, to: ArrayDeque<EditorState>): EditorState? {
        val state = from.removeLastOrNull() ?: return null
        to.addLast(current)
        current = state
        updateButtons()
        return state
    }

    private fun updateButtons() {
        canUndo = past.isNotEmpty()
        canRedo = future.isNotEmpty()
    }
}
