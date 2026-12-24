package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.html.AlertKind
import io.github.kuucheen.bettergithub.core.markup.html.Align
import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.Section
import io.github.kuucheen.bettergithub.core.markup.html.TextPart
import io.github.kuucheen.bettergithub.core.markup.html.gapBetween

@Composable
internal fun SectionView(section: Section, modifier: Modifier = Modifier) {
    val gap = LocalMarkup.current.gap(section.gapBefore)
    Box(modifier.fillMaxWidth().padding(top = gap)) { BlockView(section.block) }
}

/** Several blocks below each other, with GitHub's margins between them. */
@Composable
internal fun Blocks(blocks: List<Block>, modifier: Modifier = Modifier) {
    val markup = LocalMarkup.current
    Column(modifier) {
        blocks.forEachIndexed { index, block ->
            if (index > 0) Spacer(Modifier.height(markup.gap(gapBetween(blocks[index - 1], block))))
            BlockView(block)
        }
    }
}

@Composable
internal fun BlockView(block: Block) = when (block) {
    is Block.Paragraph -> Parts(block.parts, block.align, LocalMarkup.current.text)
    is Block.Heading -> HeadingView(block)
    is Block.Code -> CodeView(block)
    is Block.Quote -> QuoteView(block)
    is Block.Alert -> AlertView(block)
    is Block.Items -> ListView(block)
    is Block.Definitions -> DefinitionsView(block)
    is Block.Table -> TableView(block)
    is Block.Details -> DetailsView(block)
    is Block.Video -> VideoView(block)
    is Block.Drawing -> DrawingView(block)
    is Block.SuggestedChange -> SuggestedChangeView(block)
    is Block.Snippet -> SnippetView(block)
    is Block.QuotedEmail -> QuotedEmailView(block)
    is Block.Footnotes -> FootnotesView(block)
    Block.Rule -> Box(Modifier.fillMaxWidth().height(3.dp).background(PrimerTheme.colors.border.default))
}

/** Changes how the text of [content] looks. */
@Composable
internal fun WithText(change: (TextStyle) -> TextStyle, content: @Composable () -> Unit) {
    val markup = LocalMarkup.current
    CompositionLocalProvider(LocalMarkup provides markup.copy(text = change(markup.text)), content = content)
}

@Composable
private fun Parts(parts: List<TextPart>, align: Align, style: TextStyle, modifier: Modifier = Modifier) {
    val actualAlign = if (align == Align.Start) LocalMarkup.current.align else align
    if (parts.size == 1) return PartView(parts.single(), actualAlign, style, modifier)
    Column(modifier, Arrangement.spacedBy(6.dp)) { parts.forEach { PartView(it, actualAlign, style) } }
}

@Composable
private fun PartView(part: TextPart, align: Align, style: TextStyle, modifier: Modifier = Modifier) = when (part) {
    is TextPart.Words -> RichTextView(part.text, style.copy(textAlign = align.toTextAlign()), modifier.fillMaxWidth())
    is TextPart.Images -> ImageRow(part, align, modifier)
}

@Composable
private fun HeadingView(heading: Block.Heading) {
    val colors = PrimerTheme.colors
    val base = LocalMarkup.current.text
    val style = base.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = base.fontSize * headingScales[heading.level - 1],
        lineHeight = 1.3.em,
        color = if (heading.level == 6) colors.foreground.muted else base.color,
    )
    Column(Modifier.semantics { heading() }) {
        Parts(heading.parts, heading.align, style)
        if (heading.level <= 2) Divider(Modifier.padding(top = 7.dp))
    }
}

/** GitHub's sizes, with the largest ones reduced a little for the width of a phone. */
private val headingScales = listOf(1.75f, 1.45f, 1.2f, 1f, 0.875f, 0.85f)

@Composable
private fun QuoteView(quote: Block.Quote) {
    val colors = PrimerTheme.colors
    WithText({ it.copy(color = colors.foreground.muted) }) {
        Blocks(quote.blocks, Modifier.fillMaxWidth().sideBar(colors.border.default).padding(start = 16.dp))
    }
}

/** The line in front of quotes and alerts. */
private fun Modifier.sideBar(color: Color) = drawBehind { drawRect(color, Offset.Zero, Size(4.dp.toPx(), size.height)) }

@Composable
private fun AlertView(alert: Block.Alert) {
    val style = alertStyle(alert.kind)
    val markup = LocalMarkup.current
    Column(
        Modifier.fillMaxWidth().sideBar(style.border).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(markup.gap(8)),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(style.icon, null, tint = style.foreground)
            BasicText(alert.title, style = markup.text.copy(color = style.foreground, fontWeight = FontWeight.Medium))
        }
        Blocks(alert.blocks)
    }
}

private class AlertStyle(val icon: ImageVector, val foreground: Color, val border: Color)

@Composable
private fun alertStyle(kind: AlertKind): AlertStyle {
    val foreground = PrimerTheme.colors.foreground
    val border = PrimerTheme.colors.border
    return when (kind) {
        AlertKind.Note -> AlertStyle(Octicons.Info16, foreground.accent, border.accentEmphasis)
        AlertKind.Tip -> AlertStyle(Octicons.LightBulb16, foreground.success, border.successEmphasis)
        AlertKind.Important -> AlertStyle(Octicons.Report16, foreground.done, border.doneEmphasis)
        AlertKind.Warning -> AlertStyle(Octicons.Alert16, foreground.attention, border.attentionEmphasis)
        AlertKind.Caution -> AlertStyle(Octicons.Stop16, foreground.danger, border.dangerEmphasis)
    }
}

@Composable
private fun DefinitionsView(definitions: Block.Definitions) {
    val markup = LocalMarkup.current
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(markup.gap(16))) {
        definitions.entries.forEach { entry ->
            Column(verticalArrangement = Arrangement.spacedBy(markup.gap(8))) {
                WithText({ it.copy(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic) }) { Blocks(entry.term) }
                entry.descriptions.forEach { Blocks(it, Modifier.padding(start = 16.dp)) }
            }
        }
    }
}

@Composable
private fun FootnotesView(footnotes: Block.Footnotes) {
    val muted = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(LocalMarkup.current.gap(16))) {
        Divider(color = PrimerTheme.colors.border.default)
        WithText({ it.copy(fontSize = it.fontSize * 0.8f, lineHeight = it.lineHeight * 0.85f, color = muted) }) {
            ListView(footnotes.notes)
        }
    }
}

