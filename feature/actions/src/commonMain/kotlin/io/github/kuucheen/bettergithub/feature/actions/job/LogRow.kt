package io.github.kuucheen.bettergithub.feature.actions.job

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.feature.actions.api.Step
import io.github.kuucheen.bettergithub.feature.actions.details.MutedCaption
import io.github.kuucheen.bettergithub.feature.actions.log.FoldedLog
import io.github.kuucheen.bettergithub.feature.actions.log.LineKind
import io.github.kuucheen.bettergithub.feature.actions.log.LogHighlight
import io.github.kuucheen.bettergithub.feature.actions.log.LogSection
import io.github.kuucheen.bettergithub.feature.actions.log.MAX_SHOWN_CHARACTERS
import io.github.kuucheen.bettergithub.feature.actions.log.formatLogLine
import io.github.kuucheen.bettergithub.feature.actions.log.parseAnsi
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberCopy
import org.koin.compose.koinInject

/** How lines are laid out. [columns] is the length of the longest line, for scrolling all of them together. */
class LogLayout(
    val text: TextStyle,
    val columnWidth: Dp,
    val columns: Int,
    val wrapLines: Boolean,
    val showTimestamps: Boolean,
    val scroll: ScrollState,
)

@Composable
fun rememberLogLayout(model: JobModel, log: JobLog): LogLayout {
    val fontSize by koinInject<AppSettings>().codeFontSize.flow.collectAsStateWithLifecycle()
    val wrapLines by model.wrapLines.flow.collectAsStateWithLifecycle()
    val showTimestamps by model.showTimestamps.flow.collectAsStateWithLifecycle()
    val base = PrimerTheme.typography.codeBlock
    val style = remember(base, fontSize) { base.copy(fontSize = fontSize.sp) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val columnWidth = remember(style, density) { with(density) { (measurer.measure("0".repeat(100), style).size.width / 100f).toDp() } }
    val columns = remember(log) { (log.steps.values.maxOfOrNull { it.section.maxLength } ?: 0).coerceAtMost(MAX_SHOWN_CHARACTERS + 40) }
    val scroll = rememberScrollState()
    return LogLayout(style, columnWidth, columns, wrapLines, showTimestamps, scroll)
}

@Composable
fun LogRow(log: FoldedLog, line: Int, layout: LogLayout, highlight: LogHighlight?, onLongClick: () -> Unit) {
    val colors = PrimerTheme.colors
    val navigator = LocalNavigator.current
    val content = remember(log, line) { log.section.line(line) }
    val text = remember(content, colors, layout.showTimestamps, highlight) {
        formatLogLine(content, colors, layout.showTimestamps, highlight, navigator::openUrl)
    }
    val isGroup = content.kind == LineKind.Group
    val (color, background) = lineColors(content.kind)
    Row(
        Modifier.fillMaxWidth().background(background)
            .combinedClickable(onLongClick = onLongClick, onClick = { if (isGroup) log.toggle(line) else onLongClick() })
            .padding(vertical = if (isGroup) 4.dp else 1.dp),
    ) {
        val digits = log.section.lastNumber.toString().length.coerceAtLeast(2)
        Text(
            log.section.number(line)?.toString().orEmpty(),
            Modifier.width(layout.columnWidth * digits + 14.dp).padding(end = 6.dp),
            style = layout.text,
            color = colors.foreground.muted,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
        )
        Box(Modifier.width(16.dp).padding(top = 3.dp)) {
            if (isGroup) {
                val icon = if (log.isOpen(line)) Octicons.TriangleDown16 else Octicons.TriangleRight16
                Octicon(icon, if (log.isOpen(line)) "Close group" else "Open group", tint = colors.foreground.muted, size = 14.dp)
            }
        }
        if (layout.wrapLines) {
            Text(text, Modifier.weight(1f).padding(end = 8.dp), color = color, style = layout.text)
        } else {
            Box(Modifier.weight(1f).horizontalScroll(layout.scroll, overscrollEffect = null)) {
                Text(
                    text, Modifier.width(layout.columnWidth * layout.columns + 16.dp), color = color, style = layout.text, softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun lineColors(kind: LineKind): Pair<Color, Color> {
    val foreground = PrimerTheme.colors.foreground
    val background = PrimerTheme.colors.background
    return when (kind) {
        LineKind.Error -> foreground.danger to background.dangerMuted
        LineKind.Warning -> foreground.attention to background.attentionMuted
        LineKind.Notice -> foreground.accent to background.accentMuted
        LineKind.Command -> foreground.accent to Color.Transparent
        LineKind.Debug -> foreground.done to Color.Transparent
        else -> foreground.default to Color.Transparent
    }
}

/** Everything that can be done with a line. The text can be selected here, which isn't possible in the log itself. */
@Composable
fun LineSheet(log: FoldedLog, step: Step, line: Int, jobUrl: String?, onDismiss: () -> Unit) {
    val copy = rememberCopy()
    val toaster = LocalToaster.current
    val content = remember(log, line) { log.section.line(line) }
    val text = remember(content) { parseAnsi(content.text).text }
    val number = remember(log, line) { (line downTo 0).firstNotNullOfOrNull(log.section::number) ?: 1 }
    fun close(action: () -> Unit) {
        onDismiss()
        action()
    }
    BottomSheet(onDismiss, title = "${step.name}, line $number") {
        SelectionContainer(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Column {
                Text(text.take(MAX_SHOWN_CHARACTERS).ifBlank { "Empty line" }, style = PrimerTheme.typography.codeBlock)
                content.timestamp?.let { MutedCaption(it, Modifier.padding(top = 8.dp)) }
            }
        }
        Divider()
        ActionListItem("Copy line", icon = Octicons.Copy16, onClick = { close { copy(text) } })
        if (jobUrl != null) {
            ActionListItem("Copy link to line", icon = Octicons.Link16, onClick = { close { copy("$jobUrl#step:${step.number}:$number") } })
        }
        ActionListItem(
            "Copy output of this step",
            icon = Octicons.Log16,
            onClick = {
                close {
                    val bytes = log.section.bytes()
                    // The clipboard of Android can't hold more than one megabyte.
                    if (bytes.size > 400_000) {
                        toaster.show("This output is too long to copy. Download the log instead.")
                    } else {
                        copy(plainText(log.section))
                    }
                }
            },
        )
    }
}

/** The output of a step without timestamps and escape codes. */
fun plainText(section: LogSection): String = (0 until section.lineCount)
    .filter { section.kind(it) != LineKind.EndGroup }
    .joinToString("\n") { line -> section.line(line).let { it.prefix + parseAnsi(it.text).text } }
