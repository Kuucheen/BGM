package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.syntax.Languages
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import kotlinx.coroutines.flow.first

/**
 * A scrollable source file with line numbers and syntax highlighting. [fileName] decides the language.
 *
 * [selectedLines] are highlighted and scrolled into view. Tapping a line number calls [onLineClick], a long press
 * [onLineLongClick]. [gutter] adds content in front of the line numbers, such as blame information. It needs a fixed width.
 *
 * All matches of [searchQuery] are highlighted. To step through them, find them with [rememberCodeMatches] and pass one as
 * [currentMatch], which is scrolled into view.
 */
@Composable
fun CodeView(
    code: String,
    fileName: String,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    selectedLines: IntRange? = null,
    onLineClick: ((line: Int) -> Unit)? = null,
    onLineLongClick: ((line: Int) -> Unit)? = null,
    searchQuery: String = "",
    gutter: (@Composable (line: Int) -> Unit)? = null,
    currentMatch: CodeMatch? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 8.dp),
) {
    val document = remember(code) { CodeDocument(code) }
    val tokens by rememberTokens(code) { languageOfFile(fileName, code) }
    val style = rememberCodeStyle()
    val scroll = rememberScrollState()
    val lineTokens = remember(tokens) { tokens?.let { LineTokens(it, offset = 0) } }

    ScrollToLines(document, selectedLines, state)
    ScrollToMatch(document, currentMatch, style, state, scroll)

    SelectionContainer(modifier.pinchToResizeCode()) {
        LazyColumn(Modifier.fillMaxWidth(), state, contentPadding) {
            items(document.rowCount, contentType = { 0 }) { row ->
                val line = document.lineOf(row)
                val isLineStart = document.isLineStart(row)
                Row(Modifier.fillMaxWidth().selectedLine(selectedLines != null && line in selectedLines)) {
                    if (gutter != null) DisableSelection { if (isLineStart) gutter(line) }
                    if (style.showLineNumbers) {
                        LineNumber(line, document.lineCount, isLineStart, style, onLineClick, onLineLongClick)
                    }
                    val text = remember(document, row, style, lineTokens, searchQuery, currentMatch) {
                        val start = document.startOf(row)
                        val end = document.endOf(row)
                        val lineStart = document.startOf(document.rowOf(line))
                        val current = currentMatch?.takeIf { it.line == line }?.let { lineStart + it.start until lineStart + it.end }
                        style.format(code, start, end, lineTokens, marksOf(code, start, end, searchQuery, style, current))
                    }
                    val padding = if (style.showLineNumbers) 0.dp else 12.dp
                    CodeText(text, document.columns, style, scroll, Modifier.weight(1f).padding(start = padding))
                }
            }
        }
    }
}

@Composable
private fun Modifier.selectedLine(isSelected: Boolean): Modifier {
    if (!isSelected) return this
    val accent = PrimerTheme.colors.border.attentionEmphasis
    return background(PrimerTheme.colors.background.attentionMuted).drawBehind { drawRect(accent, size = Size(2.dp.toPx(), size.height)) }
}

@Composable
private fun LineNumber(
    line: Int,
    lineCount: Int,
    isVisible: Boolean,
    style: CodeStyle,
    onClick: ((Int) -> Unit)?,
    onLongClick: ((Int) -> Unit)?,
) = DisableSelection {
    val click = if (onClick == null && onLongClick == null) Modifier else Modifier.combinedClickable(
        onClickLabel = "Select line $line",
        onClick = { onClick?.invoke(line) },
        onLongClick = onLongClick?.let { { it(line) } },
    )
    Text(
        text = if (isVisible) line.toString() else "",
        modifier = click.width(style.columnWidth * lineCount.toString().length.coerceAtLeast(2) + 24.dp).padding(horizontal = 12.dp),
        style = style.numbers,
        textAlign = TextAlign.End,
        softWrap = false,
        maxLines = 1,
    )
}

/** One line of code. Without wrapping, all lines with the same [scroll] state and [columns] move together. */
@Composable
internal fun CodeText(text: AnnotatedString, columns: Int, style: CodeStyle, scroll: ScrollState, modifier: Modifier = Modifier) {
    if (style.wrapLines) {
        Text(text, modifier.fillMaxWidth().padding(end = 8.dp), style = style.text)
    } else {
        Box(modifier.horizontalScroll(scroll, overscrollEffect = null)) {
            val width = style.columnWidth * columns + 16.dp
            Text(text, Modifier.width(width), style = style.text, softWrap = false)
        }
    }
}

@Composable
private fun ScrollToLines(document: CodeDocument, lines: IntRange?, state: LazyListState) {
    LaunchedEffect(document, lines) {
        if (lines == null || document.rowCount == 0) return@LaunchedEffect
        state.scrollIntoView(document.rowOf(lines.first))
    }
}

/** Moves a row to the upper third of the screen, unless it is visible already. */
private suspend fun LazyListState.scrollIntoView(row: Int) {
    val layout = snapshotFlow { layoutInfo }.first { it.viewportSize.height > 0 }
    val visible = layout.visibleItemsInfo
    if (visible.drop(1).dropLast(2).none { it.index == row }) scrollToItem(row, -layout.viewportSize.height / 3)
}

@Composable
private fun ScrollToMatch(document: CodeDocument, match: CodeMatch?, style: CodeStyle, state: LazyListState, scroll: ScrollState) {
    val density = LocalDensity.current
    LaunchedEffect(document, match) {
        if (match == null || document.rowCount == 0) return@LaunchedEffect
        val row = document.rowOf(match.line, match.start)
        state.scrollIntoView(row)
        if (style.wrapLines) return@LaunchedEffect
        val start = document.startOf(document.rowOf(match.line)) + match.start
        // The match may still belong to the text before.
        if (start > document.text.length) return@LaunchedEffect
        val column = columnsOf(document.text, document.startOf(row), start)
        val position = with(density) { (style.columnWidth * column).roundToPx() }
        val width = with(density) { (style.columnWidth * (match.end - match.start)).roundToPx() }
        val isVisible = position >= scroll.value && position + width <= scroll.value + scroll.viewportSize
        if (!isVisible) scroll.animateScrollTo(position - scroll.viewportSize / 3)
    }
}

/**
 * A short piece of code inside other content. It doesn't scroll vertically. [language] is a name such as `kotlin`.
 * It has no background, so that it fits into boxes of any color.
 */
@Composable
fun CodeBlock(code: String, language: String?, modifier: Modifier = Modifier) {
    val text = remember(code) { code.trimEnd().replace("\r\n", "\n") }
    val document = remember(text) { CodeDocument(text) }
    val tokens by rememberTokens(text) { language?.let(Languages::byName) }
    val style = rememberCodeStyle()
    val formatted = remember(document, tokens, style) { style.format(document, tokens?.let { LineTokens(it, offset = 0) }) }
    val scroll = if (style.wrapLines) Modifier else Modifier.horizontalScroll(rememberScrollState())
    SelectionContainer(modifier) {
        Text(
            formatted,
            Modifier.fillMaxWidth().then(scroll).padding(horizontal = 12.dp, vertical = 8.dp),
            style = style.text,
            softWrap = style.wrapLines,
        )
    }
}

private fun CodeStyle.format(document: CodeDocument, tokens: LineTokens?): AnnotatedString = buildAnnotatedString {
    repeat(document.rowCount) { row ->
        // Without wrapping, lines of any length would get wider than what can be laid out.
        if (row > 0 && (document.isLineStart(row) || !wrapLines)) append('\n')
        append(format(document.text, document.startOf(row), document.endOf(row), tokens))
    }
}
