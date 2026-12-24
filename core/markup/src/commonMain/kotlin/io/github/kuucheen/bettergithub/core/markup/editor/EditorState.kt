package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Holds what is being written, including the cursor. */
@Stable
internal class EditorState(initial: TextFieldValue) {
    private val outsideChanges = OutsideChanges(initial.text)
    var onTextChange: (String) -> Unit = {}

    var value by mutableStateOf(initial)
        private set

    val content: EditorText get() = EditorText(value.text, value.selection)

    fun onValueChange(new: TextFieldValue) {
        val old = content
        val continued = EditorText(new.text, new.selection).continueLine(before = old)
        if (continued != null) update(continued) else change(new)
    }

    fun edit(change: EditorText.() -> EditorText) = update(content.change())

    fun onOutsideText(text: String) {
        if (outsideChanges.isFromOutside(text) && text != value.text) {
            val adapted = content.withTextFromOutside(text)
            value = TextFieldValue(adapted.text, adapted.selection)
        }
    }

    private fun update(new: EditorText) = change(TextFieldValue(new.text, new.selection))

    private fun change(new: TextFieldValue) {
        val isEdited = new.text != value.text
        value = new
        if (isEdited) {
            outsideChanges.onTyped(new.text)
            onTextChange(new.text)
        }
    }

    companion object {
        val Saver = Saver<EditorState, List<Any>>(
            save = { listOf(it.value.text, it.value.selection.start, it.value.selection.end) },
            restore = { (text, start, end) -> EditorState(TextFieldValue(text as String, TextRange(start as Int, end as Int))) },
        )
    }
}

@Composable
internal fun rememberEditorState(text: String, onTextChange: (String) -> Unit): EditorState {
    val state = rememberSaveable(saver = EditorState.Saver) { EditorState(TextFieldValue(text, TextRange(text.length))) }
    SideEffect {
        state.onTextChange = onTextChange
        state.onOutsideText(text)
    }
    return state
}
