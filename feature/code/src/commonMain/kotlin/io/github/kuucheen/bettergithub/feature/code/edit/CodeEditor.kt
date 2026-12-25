package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.CodeColors
import io.github.kuucheen.bettergithub.core.code.rememberCodeColors
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** A text field for source code with line numbers. All [matches] of a search are marked, the one at [currentMatch] stands out. */
@Composable
fun CodeEditor(
    text: TextFieldState,
    fileName: String,
    wrapLines: Boolean,
    modifier: Modifier = Modifier,
    matches: List<TextRange> = emptyList(),
    currentMatch: Int = 0,
) {
    val colors = PrimerTheme.colors
    val style = PrimerTheme.typography.codeBlock.copy(color = colors.foreground.default)
    val vertical = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val syntax = rememberCodeColors(text, fileName)
    val marks = rememberUpdatedState(EditorMarks(matches, currentMatch, colors.background.attentionMuted, colors.background.attentionEmphasis))
    val look = remember(syntax) { EditorLook(syntax, marks) }
    LaunchedEffect(matches, currentMatch) {
        val match = matches.getOrNull(currentMatch) ?: return@LaunchedEffect
        val source = text.text
        val position = shownPosition(source.indices.filter { source[it] == '\t' }, match.min)
        layout?.let { vertical.animateScrollTo((it.getLineTop(it.lineOf(position)) - vertical.viewportSize / 3).toInt().coerceAtLeast(0)) }
    }
    BoxWithConstraints(modifier.background(colors.background.default)) {
        val height = maxHeight
        Row(Modifier.fillMaxSize().verticalScroll(vertical)) {
            LineNumbers(text, layout.takeIf { wrapLines }, style)
            BoxWithConstraints(Modifier.weight(1f)) {
                val width = if (wrapLines) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth)
                }
                BasicTextField(
                    state = text,
                    modifier = width
                        .heightIn(min = height)
                        .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
                    inputTransformation = KeepIndentation,
                    outputTransformation = look,
                    textStyle = style,
                    cursorBrush = SolidColor(colors.foreground.accent),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false),
                    onTextLayout = { result -> layout = result() },
                )
            }
        }
    }
}

private fun TextLayoutResult.lineOf(offset: Int): Int = getLineForOffset(offset.coerceAtMost(layoutInput.text.length))

/** With wrapped lines only the first row of each line gets a number, which needs the [layout]. */
@Composable
private fun LineNumbers(text: TextFieldState, layout: TextLayoutResult?, style: TextStyle) {
    val numbers = remember(text.text, layout) {
        if (layout == null) (1..text.text.count { it == '\n' } + 1).joinToString("\n") else numbersOfRows(layout)
    }
    Text(
        numbers,
        Modifier.padding(start = 12.dp, top = 8.dp).widthIn(min = 24.dp),
        style = style,
        color = PrimerTheme.colors.foreground.muted,
        textAlign = TextAlign.End,
        softWrap = false,
    )
}

private fun numbersOfRows(layout: TextLayoutResult): String = buildString {
    val text = layout.layoutInput.text
    var number = 0
    for (row in 0 until layout.lineCount) {
        if (row > 0) append('\n')
        val start = layout.getLineStart(row)
        if (start == 0 || text[start - 1] == '\n') append(++number)
    }
}

private const val TAB = "    "

private data class EditorMarks(val matches: List<TextRange>, val current: Int, val color: Color, val currentColor: Color)

/**
 * Colors the code, marks what was searched for, and shows tabs as wide as they should be, which text fields don't do.
 * It reads everything as state, because the connection to the keyboard is lost when a text field gets another transformation.
 */
private class EditorLook(private val syntax: CodeColors, private val marks: State<EditorMarks>) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val text = originalText
        val tabs = text.indices.filter { text[it] == '\t' }
        tabs.asReversed().forEach { replace(it, it + 1, TAB) }
        syntax.of(text.toString()).forEach { addStyle(it.item, shownPosition(tabs, it.start), shownPosition(tabs, it.end)) }
        val marks = marks.value
        marks.matches.forEachIndexed { index, match ->
            // The matches may still belong to the text before the last key press.
            if (match.max > text.length) return@forEachIndexed
            addStyle(
                SpanStyle(background = if (index == marks.current) marks.currentColor else marks.color),
                shownPosition(tabs, match.min),
                shownPosition(tabs, match.max),
            )
        }
    }
}

/** Where the character at [offset] is on screen when the characters at [tabs] have become wider. */
private fun shownPosition(tabs: List<Int>, offset: Int): Int {
    val before = tabs.binarySearch(offset).let { if (it < 0) -it - 1 else it }
    return offset + before * (TAB.length - 1)
}

/** Starts new lines below the first letter of the line before. */
private object KeepIndentation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (changes.changeCount != 1) return
        val inserted = changes.getRange(0)
        if (inserted.length != 1 || changes.getOriginalRange(0).length != 0 || charAt(inserted.min) != '\n') return
        val text = toString()
        val indentation = text.substring(text.lastIndexOf('\n', inserted.min - 1) + 1, inserted.min).takeWhile { it == ' ' || it == '\t' }
        if (indentation.isEmpty()) return
        replace(inserted.max, inserted.max, indentation)
        selection = TextRange(inserted.max + indentation.length)
    }
}
