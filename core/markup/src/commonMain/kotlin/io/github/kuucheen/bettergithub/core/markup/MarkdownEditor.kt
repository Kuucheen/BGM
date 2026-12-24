package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.markup.editor.EditorState
import io.github.kuucheen.bettergithub.core.markup.editor.EditorTabs
import io.github.kuucheen.bettergithub.core.markup.editor.EditorToolbar
import io.github.kuucheen.bettergithub.core.markup.editor.MarkdownPreview
import io.github.kuucheen.bettergithub.core.markup.editor.SuggestionList
import io.github.kuucheen.bettergithub.core.markup.editor.rememberEditorState
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/**
 * GitHub's comment box: Write and Preview tabs, a formatting toolbar and suggestions for `@people` and `#issues`.
 *
 * [mentions] are suggested first, usually the people already taking part. [suggestedLines] is the code a review comment
 * is about; with it, the toolbar offers to suggest a change.
 */
@Composable
fun MarkdownEditor(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Leave a comment",
    repo: RepoId? = null,
    mentions: List<String> = emptyList(),
    minLines: Int = 6,
    enabled: Boolean = true,
    suggestedLines: String? = null,
) {
    val state = rememberEditorState(text, onTextChange)
    val interactions = remember { MutableInteractionSource() }
    val isFocused by interactions.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    var isPreview by rememberSaveable { mutableStateOf(false) }
    val colors = PrimerTheme.colors
    val border = if (isFocused) colors.border.accentEmphasis else colors.control.border
    Column(
        modifier.fillMaxWidth().clip(EditorShape)
            .background(if (enabled) colors.background.default else colors.control.bgDisabled)
            .border(if (isFocused) 2.dp else 1.dp, border, EditorShape),
    ) {
        EditorTabs(isPreview, onSelect = { isPreview = it })
        if (isPreview) {
            MarkdownPreview(state.value.text, repo, Modifier.heightIn(min = LINE_HEIGHT * minLines).padding(12.dp))
        } else {
            EditorField(state, placeholder, minLines, enabled, interactions, Modifier.focusRequester(focus))
            if (enabled) {
                if (isFocused) SuggestionList(state, repo, mentions)
                Divider()
                EditorToolbar(
                    hasRepo = repo != null,
                    suggestedLines = suggestedLines,
                    onEdit = { change ->
                        focus.requestFocus()
                        state.edit(change)
                    },
                )
            }
        }
    }
}

@Composable
private fun EditorField(
    state: EditorState,
    placeholder: String,
    minLines: Int,
    enabled: Boolean,
    interactions: MutableInteractionSource,
    modifier: Modifier,
) {
    val colors = PrimerTheme.colors
    val style = PrimerTheme.typography.bodyLarge
    BasicTextField(
        value = state.value,
        onValueChange = state::onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        textStyle = style.copy(color = if (enabled) colors.foreground.default else colors.control.fgDisabled),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = minLines,
        // Longer texts scroll inside the box, which keeps the toolbar within reach.
        maxLines = maxOf(minLines, MAX_LINES),
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.foreground.accent),
        decorationBox = { field ->
            Box(Modifier.padding(12.dp)) {
                if (state.value.text.isEmpty()) Text(placeholder, style = style, color = colors.control.fgPlaceholder)
                field()
            }
        },
    )
}

private val EditorShape = RoundedCornerShape(6.dp)
private val LINE_HEIGHT = 24.dp
private const val MAX_LINES = 14
