package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.DiffLine
import io.github.kuucheen.bettergithub.core.code.DiffLineKind
import io.github.kuucheen.bettergithub.core.code.DiffRange
import io.github.kuucheen.bettergithub.core.code.parsePatch
import io.github.kuucheen.bettergithub.core.code.rememberCodeColors
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import kotlinx.coroutines.flow.drop

private const val CONTEXT_LINES = 3

/** The lines a comment is about, with a few above them. */
internal fun excerptOf(diffHunk: String, range: DiffRange?): List<DiffLine> {
    val lines = parsePatch(diffHunk).filter { it.kind != DiffLineKind.Hunk && it.kind != DiffLineKind.NoNewline }
    val first = range?.let { lines.indexOfFirst { line -> line in range } }?.takeIf { it >= 0 } ?: lines.lastIndex
    return lines.drop((first - CONTEXT_LINES).coerceAtLeast(0))
}

/** The part of the diff above a comment in the conversation. */
@Composable
fun DiffExcerpt(thread: ReviewThread, modifier: Modifier = Modifier) {
    val lines = remember(thread.diffHunk, thread.originalRange) { excerptOf(thread.diffHunk, thread.originalRange) }
    if (lines.isEmpty()) return
    val code = remember(lines) { lines.joinToString("\n") { it.text } }
    val colors = rememberCodeColors(code, thread.path)
    val texts = remember(code, colors) {
        val colored = AnnotatedString(code, colors)
        var start = 0
        lines.map { line -> colored.subSequence(start, start + line.text.length).also { start += line.text.length + 1 } }
    }
    val digits = lines.maxOf { (it.newLine ?: it.oldLine ?: 0).toString().length }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        Column(Modifier.horizontalScroll(rememberScrollState()).width(IntrinsicSize.Max).widthIn(min = width).padding(vertical = 4.dp)) {
            lines.forEachIndexed { index, line -> ExcerptLine(line, texts[index], digits) }
        }
    }
}

@Composable
private fun ExcerptLine(line: DiffLine, text: AnnotatedString, digits: Int) {
    val diff = PrimerTheme.colors.diff
    val style = PrimerTheme.typography.codeBlock
    val (background, numberBackground, marker) = when (line.kind) {
        DiffLineKind.Addition -> Triple(diff.additionLineBg, diff.additionNumberBg, "+")
        DiffLineKind.Deletion -> Triple(diff.deletionLineBg, diff.deletionNumberBg, "-")
        else -> Triple(Color.Transparent, Color.Transparent, " ")
    }
    Row(Modifier.fillMaxWidth().background(background)) {
        Text(
            (line.newLine ?: line.oldLine ?: 0).toString().padStart(digits),
            Modifier.background(numberBackground).padding(horizontal = 8.dp),
            style = style,
            color = PrimerTheme.colors.foreground.muted,
        )
        Text(marker, Modifier.padding(horizontal = 6.dp), style = style, color = PrimerTheme.colors.foreground.muted)
        Text(text, Modifier.padding(end = 12.dp), style = style, softWrap = false)
    }
}
