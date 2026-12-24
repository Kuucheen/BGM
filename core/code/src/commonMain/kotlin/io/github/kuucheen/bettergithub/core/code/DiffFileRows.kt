package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

private val markerPadding = 6.dp
private val twoNumbersMinWidth = 600.dp

/**
 * Adds a changed file with a sticky header to a lazy list, so that long diffs stay smooth.
 * The highlighting, wrapping and font size follow the settings of the app.
 *
 * Keep the [file] object instead of creating it anew each time, because it remembers its highlighted lines and scroll position.
 * Put the list into a `SelectionContainer` to let people copy code, and use [pinchToResizeCode] on it.
 */
fun LazyListScope.diffFile(file: DiffFile, options: DiffFileOptions = DiffFileOptions()) {
    val state = file.state
    val id = "diff-${state.id}"
    stickyHeader(key = id, contentType = "diff-header") {
        // The header is on screen as long as any line is.
        if (!options.collapsed) LaunchedEffect(state) { state.highlight() }
        DiffFileHeader(file, options)
    }
    if (!options.collapsed) {
        val message = file.messageInsteadOfLines()
        when {
            message != null -> item(key = "$id-message", contentType = "diff-message") { DiffMessage(message, options.onOpenFile) }
            options.split -> items(state.splitRows.size, { "$id-$it" }, { "diff-split" }) { SplitLine(state, state.splitRows[it], options) }
            else -> items(state.lines.size, { "$id-$it" }, { state.lines[it].kind }) { UnifiedLine(state, it, options) }
        }
        item(key = "$id-end", contentType = "diff-end") { Divider(color = PrimerTheme.colors.border.default) }
    }
    item(key = "$id-space", contentType = "diff-space") { Spacer(Modifier.height(12.dp)) }
}

@Composable
private fun UnifiedLine(state: DiffFileState, index: Int, options: DiffFileOptions) {
    val line = state.lines[index]
    Column {
        when (line.kind) {
            DiffLineKind.Hunk -> HunkHeader(line)
            DiffLineKind.NoNewline -> NoNewlineNote(state)
            else -> {
                val style = rememberCodeStyle()
                val showsBothNumbers = state.hasBothSides && isWide()
                val numbers = if (showsBothNumbers) listOf(line.oldLine, line.newLine) else listOf(line.newLine ?: line.oldLine)
                Row(Modifier.fillMaxWidth()) { LineContent(state, index, null, numbers, style, options) }
                Annotations(options, DiffSide.Left to line.oldLine, DiffSide.Right to line.newLine)
            }
        }
    }
}

@Composable
private fun isWide(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= twoNumbersMinWidth

@Composable
private fun SplitLine(state: DiffFileState, row: SplitRow, options: DiffFileOptions) {
    val left = row.left?.let(state.lines::get)
    val right = row.right?.let(state.lines::get)
    if (row.left == row.right && left?.kind == DiffLineKind.Hunk) return HunkHeader(left)
    if (row.left == row.right && left?.kind == DiffLineKind.NoNewline) return NoNewlineNote(state)
    val style = rememberCodeStyle()
    Column {
        val leftColor = left.lineColor()
        val rightColor = right.lineColor()
        val halves = Modifier.fillMaxWidth().drawBehind {
            // The half with less text has to be as high as the other one.
            val half = Size(size.width / 2, size.height)
            drawRect(leftColor, size = half)
            drawRect(rightColor, Offset(half.width, 0f), half)
        }
        Row(halves) {
            listOf(DiffSide.Left to row.left, DiffSide.Right to row.right).forEach { (side, index) ->
                Row(Modifier.weight(1f)) {
                    when {
                        index == null -> Unit
                        state.lines[index].kind == DiffLineKind.NoNewline -> NoNewlineNote(state)
                        else -> LineContent(state, index, side, listOf(state.lines[index].numberOn(side)), style, options)
                    }
                }
            }
        }
        Annotations(options, DiffSide.Left to left?.numberOn(DiffSide.Left), DiffSide.Right to right?.numberOn(DiffSide.Right))
    }
}

@Composable
private fun DiffLine?.lineColor(): Color = when (this?.kind) {
    null -> PrimerTheme.colors.diff.emptyBg
    DiffLineKind.Addition -> PrimerTheme.colors.diff.additionLineBg
    DiffLineKind.Deletion -> PrimerTheme.colors.diff.deletionLineBg
    else -> Color.Transparent
}

/** Line numbers, `+` or `-`, and the code. */
@Composable
private fun RowScope.LineContent(
    state: DiffFileState,
    index: Int,
    side: DiffSide?,
    numbers: List<Int?>,
    style: CodeStyle,
    options: DiffFileOptions,
) {
    val line = state.lines[index]
    val numberWidth = (style.columnWidth * state.digits + 12.dp) * numbers.size
    val isSelected = state.selection.contains(index, side) || options.selectedLines?.contains(line) == true
    Row(Modifier.weight(1f).lineBackground(line, numberWidth, isSelected, drawsLine = side == null)) {
        LineNumbers(state, LineSelection.Cell(index, side), line, numbers, numberWidth, style, options.onComment)
        Marker(line, style)
        val highlighting = state.highlighting
        val colors = PrimerTheme.colors.diff
        val wordColor = if (line.kind == DiffLineKind.Addition) colors.additionWordBg else colors.deletionWordBg
        val text = remember(line, highlighting, style, wordColor) { style.format(line, index, highlighting, wordColor) }
        CodeText(text, state.columns, style, state.scroll, Modifier.weight(1f))
    }
}

@Composable
private fun Modifier.lineBackground(line: DiffLine, numberWidth: Dp, isSelected: Boolean, drawsLine: Boolean): Modifier {
    val colors = PrimerTheme.colors
    val lineColor = if (drawsLine) line.lineColor() else Color.Transparent
    val numberColor = when (line.kind) {
        DiffLineKind.Addition -> colors.diff.additionNumberBg
        DiffLineKind.Deletion -> colors.diff.deletionNumberBg
        else -> Color.Transparent
    }
    val selectionColor = colors.background.attentionMuted
    val accentColor = colors.border.attentionEmphasis
    return drawBehind {
        val left = numberWidth.toPx()
        drawRect(numberColor, size = Size(left, size.height))
        drawRect(lineColor, Offset(left, 0f), Size(size.width - left, size.height))
        if (isSelected) {
            drawRect(selectionColor)
            drawRect(accentColor, size = Size(2.dp.toPx(), size.height))
        }
    }
}

@Composable
private fun LineNumbers(
    state: DiffFileState,
    cell: LineSelection.Cell,
    line: DiffLine,
    numbers: List<Int?>,
    width: Dp,
    style: CodeStyle,
    onComment: ((DiffSide, Int, Int) -> Unit)?,
) = DisableSelection {
    val actions = if (onComment == null) Modifier else Modifier.commentActions(state, cell, line, onComment)
    val color = if (line.isChange) PrimerTheme.colors.foreground.default else PrimerTheme.colors.foreground.muted
    Row(actions.width(width)) {
        numbers.forEach { number ->
            Text(
                text = number?.toString().orEmpty(),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                color = color,
                style = style.numbers,
                textAlign = TextAlign.End,
                softWrap = false,
                maxLines = 1,
            )
        }
    }
}

/** Tapping a number comments on the line, holding and dragging on several ones. */
@Composable
private fun Modifier.commentActions(
    state: DiffFileState,
    cell: LineSelection.Cell,
    line: DiffLine,
    onComment: (DiffSide, Int, Int) -> Unit,
): Modifier {
    val currentOnComment by rememberUpdatedState(onComment)
    val haptics = LocalHapticFeedback.current
    val selection = state.selection
    fun comment(range: DiffRange?) {
        if (range != null) currentOnComment(range.side, range.startLine, range.endLine)
    }
    DisposableEffect(selection, cell) { onDispose { selection.onRemoved(cell) } }
    return onPlaced { selection.onPlaced(cell, it) }
        .clickable(onClickLabel = "Comment on line ${line.newLine ?: line.oldLine}") {
            comment(commentRange(state.lines, cell.index..cell.index, cell.side))
        }
        .pointerInput(selection, cell) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    selection.begin(cell)
                },
                onDragEnd = { comment(selection.finish()) },
                onDragCancel = selection::cancel,
                onDrag = { change, _ -> selection.dragTo(change.position) },
            )
        }
}

@Composable
private fun Marker(line: DiffLine, style: CodeStyle) = DisableSelection {
    val marker = when (line.kind) {
        DiffLineKind.Addition -> "+"
        DiffLineKind.Deletion -> "-"
        else -> ""
    }
    Text(marker, Modifier.padding(horizontal = markerPadding).width(style.columnWidth), style = style.text, softWrap = false, maxLines = 1)
}

private fun CodeStyle.format(line: DiffLine, index: Int, highlighting: DiffHighlighting?, wordColor: Color): AnnotatedString {
    val words = highlighting?.changedWordsOf(index).orEmpty().map { TextMark(it.first, it.last + 1, wordColor) }
    val end = line.text.length.coerceAtMost(MAX_ROW_LENGTH)
    val text = format(line.text, 0, end, highlighting?.tokensOf(index), words)
    val hidden = line.text.length - end
    if (hidden == 0) return text
    return buildAnnotatedString {
        append(text)
        withStyle(SpanStyle(numbers.color)) { append(" … ${formatNumber(hidden)} more characters") }
    }
}

@Composable
private fun HunkHeader(line: DiffLine) = DisableSelection {
    val colors = PrimerTheme.colors.diff
    Text(
        text = line.text,
        modifier = Modifier.fillMaxWidth().background(colors.hunkLineBg).padding(horizontal = 12.dp, vertical = 5.dp),
        color = colors.hunkLineFg,
        style = rememberCodeStyle().text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun NoNewlineNote(state: DiffFileState) = DisableSelection {
    val start = rememberCodeStyle().columnWidth * state.digits + 12.dp + markerPadding
    Text(
        text = "No newline at end of file",
        modifier = Modifier.padding(start = start, top = 2.dp, bottom = 2.dp),
        color = PrimerTheme.colors.foreground.danger,
        style = PrimerTheme.typography.caption,
    )
}

@Composable
private fun Annotations(options: DiffFileOptions, vararg lines: Pair<DiffSide, Int?>) {
    val annotation = options.annotation ?: return
    lines.forEach { (side, line) ->
        if (line != null && (side to line) in options.annotatedLines) annotation(side, line)
    }
}
