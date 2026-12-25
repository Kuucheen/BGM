package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.NO_LIGATURES
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.RichText
import kotlinx.coroutines.delay

private val BoxShape = RoundedCornerShape(6.dp)

@Composable
private fun codeStyle(): TextStyle =
    PrimerTheme.typography.codeBlock.copy(color = LocalMarkup.current.text.color, fontFeatureSettings = NO_LIGATURES)

@Composable
internal fun CodeView(code: Block.Code) {
    Box(Modifier.fillMaxWidth().clip(BoxShape).background(PrimerTheme.colors.background.muted)) {
        // The end of every line can be scrolled out from under the button.
        ScrollingCode(code.text, endPadding = 42.dp)
        CopyButton(code.source)
    }
}

@Composable
private fun ScrollingCode(text: RichText, endPadding: Dp = 14.dp) {
    Box(Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, top = 12.dp, end = endPadding, bottom = 12.dp)) {
        RichTextView(text, codeStyle(), softWrap = false)
    }
}

@Composable
private fun BoxScope.CopyButton(source: String) {
    // The replacement, LocalClipboard, can't create entries in shared code yet.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val colors = PrimerTheme.colors
    var isCopied by remember { mutableStateOf(false) }
    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(COPIED_MILLIS)
            isCopied = false
        }
    }
    Box(
        Modifier.align(Alignment.TopEnd).padding(4.dp).size(34.dp).clip(BoxShape).background(colors.background.muted)
            .clickable(role = Role.Button) {
                clipboard.setText(AnnotatedString(source))
                isCopied = true
            }
            .semantics { contentDescription = if (isCopied) "Copied" else "Copy code" },
        Alignment.Center,
    ) {
        if (isCopied) {
            Octicon(Octicons.Check16, null, tint = colors.foreground.success)
        } else {
            Octicon(Octicons.Copy16, null, tint = colors.foreground.muted)
        }
    }
}

/** A frame with a title, for code that isn't just a code block. */
@Composable
private fun CodeFrame(header: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(BoxShape).border(1.dp, PrimerTheme.colors.border.default, BoxShape)) {
        DisableSelection {
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 6.dp), Alignment.CenterStart) {
                header()
            }
        }
        Divider(color = PrimerTheme.colors.border.default)
        content()
    }
}

@Composable
private fun FrameTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)

/** The source of a diagram, formula or map, with a way to see the real thing. */
@Composable
internal fun DrawingView(drawing: Block.Drawing) {
    val openPage = LocalMarkup.current.actions.openPage
    CodeFrame(
        header = {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                FrameTitle(drawingName(drawing.kind), Modifier.weight(1f))
                if (openPage != null) LinkText("Open in browser", openPage)
            }
        },
    ) {
        Box(Modifier.background(PrimerTheme.colors.background.muted).fillMaxWidth()) { ScrollingCode(RichText(drawing.source)) }
    }
}

private fun drawingName(kind: String): String = when (kind) {
    "mermaid" -> "Mermaid diagram"
    "math" -> "Formula"
    "geojson", "topojson" -> "Map"
    "stl" -> "3D model"
    else -> "Diagram"
}

@Composable
internal fun SuggestedChangeView(change: Block.SuggestedChange) {
    val diff = PrimerTheme.colors.diff
    CodeFrame(header = { FrameTitle("Suggested change") }) {
        ScrollingLines {
            change.lines.forEach { line ->
                val style = codeStyle()
                Row(Modifier.fillMaxWidth().background(if (line.isAddition) diff.additionLineBg else diff.deletionLineBg)) {
                    DisableSelection {
                        BasicText(if (line.isAddition) "+" else "-", Modifier.width(28.dp), style.copy(textAlign = TextAlign.Center))
                    }
                    RichTextView(
                        line.text,
                        style,
                        Modifier.padding(end = 12.dp),
                        softWrap = false,
                        changedWord = if (line.isAddition) diff.additionWordBg else diff.deletionWordBg,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SnippetView(snippet: Block.Snippet) {
    val openLink = LocalMarkup.current.actions.openLink
    val muted = PrimerTheme.colors.foreground.muted
    val numberWidth = (snippet.lines.maxOfOrNull { it.number.length } ?: 0) * 8 + 20
    CodeFrame(
        header = {
            Column(Modifier.fillMaxWidth().clickable { openLink(snippet.url) }) {
                Text(
                    snippet.title,
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.link,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
                Text(snippet.subtitle, style = PrimerTheme.typography.caption, color = muted)
            }
        },
    ) {
        ScrollingLines(Modifier.padding(vertical = 8.dp)) {
            snippet.lines.forEach { line ->
                Row {
                    DisableSelection {
                        val style = codeStyle().copy(color = muted, textAlign = TextAlign.End)
                        BasicText(line.number, Modifier.width(numberWidth.dp).padding(end = 12.dp), style)
                    }
                    RichTextView(line.text, codeStyle(), Modifier.padding(end = 12.dp), softWrap = false)
                }
            }
        }
    }
}

/** Scrolls all lines together and makes them as wide as the longest one, or as the screen. */
@Composable
private fun ScrollingLines(modifier: Modifier = Modifier, lines: @Composable ColumnScope.() -> Unit) {
    var visibleWidth by remember { mutableStateOf(0.dp) }
    Column(
        Modifier
            .layout { measurable, constraints ->
                if (constraints.hasBoundedWidth) visibleWidth = constraints.maxWidth.toDp()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .then(modifier)
            .width(IntrinsicSize.Max)
            .widthIn(min = visibleWidth),
        content = lines,
    )
}

private const val COPIED_MILLIS = 2_000L
