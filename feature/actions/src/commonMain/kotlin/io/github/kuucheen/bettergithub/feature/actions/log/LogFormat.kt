package io.github.kuucheen.bettergithub.feature.actions.log

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.feature.actions.workflow.text

/** Longer lines are cut off on screen, because laying out hundreds of thousands of characters would freeze the app. */
const val MAX_SHOWN_CHARACTERS = 3_000

/** What is searched for: every occurrence of [query] is highlighted, the one at [current] stands out. */
data class LogHighlight(val query: String, val current: Int?)

private val LINK = Regex("""https?://[^\s"'<>`|\\]+""")

/** Turns a line of a log into styled text. */
fun formatLogLine(
    line: LogLine,
    colors: PrimerColors,
    showTimestamp: Boolean,
    highlight: LogHighlight?,
    onLink: (String) -> Unit,
): AnnotatedString {
    val ansi = parseAnsi(line.text)
    val shown = ansi.text.take(MAX_SHOWN_CHARACTERS)
    return buildAnnotatedString {
        if (showTimestamp && line.timestamp != null) {
            withStyle(SpanStyle(color = colors.foreground.muted)) { append(line.timestamp.substring(11, 19)).also { append("  ") } }
        }
        if (line.prefix.isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(line.prefix) }
        val offset = length
        append(shown)
        fun mark(style: SpanStyle, start: Int, end: Int) {
            if (start < shown.length) addStyle(style, offset + start, offset + minOf(end, shown.length))
        }
        ansi.spans.forEach { mark(it.style.toSpanStyle(colors), it.start, it.end) }
        val linkStyles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
        fun link(address: String, start: Int, end: Int) {
            if (start < end) addLink(LinkAnnotation.Clickable(address, linkStyles) { onLink(address) }, offset + start, offset + end)
        }
        ansi.spans.forEach { span -> span.style.link?.let { link(it, span.start, minOf(span.end, shown.length)) } }
        if ("://" in shown) {
            LINK.findAll(shown).forEach { match ->
                val address = match.value.trimEnd('.', ',', ':', ';', ')', ']')
                link(address, match.range.first, match.range.first + address.length)
            }
        }
        if (highlight != null) {
            occurrences(ansi.text, highlight.query).forEach { start ->
                val background = if (start == highlight.current) colors.background.attentionEmphasis else colors.background.attentionMuted
                val color = if (start == highlight.current) colors.foreground.onEmphasis else Color.Unspecified
                mark(SpanStyle(color = color, background = background), start, start + highlight.query.length)
            }
        }
        val hidden = ansi.text.length - shown.length
        if (hidden > 0) {
            withStyle(SpanStyle(color = colors.foreground.muted)) { append(" … ${formatNumber(hidden)} more characters") }
        }
    }
}

private fun AnsiStyle.toSpanStyle(colors: PrimerColors): SpanStyle {
    val text = foreground?.toColor(colors)
    val behind = background?.toColor(colors)
    val color = if (inverse) behind ?: colors.background.default else text
    return SpanStyle(
        color = (color ?: Color.Unspecified).let { if (dim) (color ?: colors.foreground.default).copy(alpha = 0.65f) else it },
        background = (if (inverse) text ?: colors.foreground.default else behind) ?: Color.Unspecified,
        fontWeight = if (bold) FontWeight.SemiBold else null,
        fontStyle = if (italic) FontStyle.Italic else null,
        textDecoration = when {
            underline && strikethrough -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
            underline -> TextDecoration.Underline
            strikethrough -> TextDecoration.LineThrough
            else -> null
        },
    )
}

private fun AnsiColor.toColor(colors: PrimerColors): Color = when (this) {
    is AnsiColor.Rgb -> Color(0xFF000000 or rgb.toLong())
    is AnsiColor.Palette -> with(colors.ansi) {
        when (index) {
            0 -> black
            1 -> red
            2 -> green
            3 -> yellow
            4 -> blue
            5 -> magenta
            6 -> cyan
            7 -> white
            8 -> blackBright
            9 -> redBright
            10 -> greenBright
            11 -> yellowBright
            12 -> blueBright
            13 -> magentaBright
            14 -> cyanBright
            15 -> whiteBright
            else -> Color(0xFF000000 or paletteRgb(index).toLong())
        }
    }
}
