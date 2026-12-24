package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.github.kuucheen.bettergithub.core.code.syntax.TokenList
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import kotlin.math.roundToInt
import org.koin.compose.koinInject

private val fontSizes = 8..24
private const val LINE_HEIGHT = 1.6f

/** Code has to show the characters that are really there, not `≠` for `!=`. Skia only understands this without quotes. */
internal const val NO_LIGATURES = "calt 0, liga 0"

/** How code looks, according to the theme and the settings of the app. */
@Immutable
internal class CodeStyle(
    val text: TextStyle,
    val numbers: TextStyle,
    /** The width of one character. */
    val columnWidth: Dp,
    val wrapLines: Boolean,
    val showLineNumbers: Boolean,
    private val tokenStyles: List<SpanStyle>,
    val matchColor: Color,
    val currentMatchColor: Color,
) {
    fun of(type: TokenType): SpanStyle = tokenStyles[type.ordinal]
}

@Composable
internal fun rememberCodeStyle(): CodeStyle {
    val settings = koinInject<AppSettings>()
    val fontSize by settings.codeFontSize.flow.collectAsState()
    val wrapLines by settings.codeWrapLines.flow.collectAsState()
    val showLineNumbers by settings.codeShowLineNumbers.flow.collectAsState()
    val key = CodeStyleKey(fontSize, wrapLines, showLineNumbers, PrimerTheme.colors, PrimerTheme.typography.mono, LocalDensity.current)
    val fonts = LocalFontFamilyResolver.current
    return remember(key) { CodeStyleCache.get(key) { TextMeasurer(fonts, key.density, LayoutDirection.Ltr) } }
}

private data class CodeStyleKey(
    val fontSize: Int,
    val wrapLines: Boolean,
    val showLineNumbers: Boolean,
    val colors: PrimerColors,
    val font: FontFamily,
    val density: Density,
) {
    fun createStyle(measurer: TextMeasurer): CodeStyle {
        val text = TextStyle(
            color = colors.foreground.default,
            fontFamily = font,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * LINE_HEIGHT).sp,
            fontFeatureSettings = NO_LIGATURES,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
        val sample = measurer.measure("0".repeat(SAMPLE_LENGTH), text, softWrap = false)
        return CodeStyle(
            text = text,
            numbers = text.copy(color = colors.foreground.muted),
            columnWidth = with(density) { (sample.multiParagraph.maxIntrinsicWidth / SAMPLE_LENGTH).toDp() },
            wrapLines = wrapLines,
            showLineNumbers = showLineNumbers,
            tokenStyles = TokenType.entries.map(colors::styleOf),
            matchColor = colors.background.attentionMuted,
            currentMatchColor = colors.border.attentionEmphasis.copy(alpha = 0.6f),
        )
    }
}

/** Every line of a diff is an item of its own and needs the style, but measuring the font each time would be slow. */
private object CodeStyleCache {
    private var last: Pair<CodeStyleKey, CodeStyle>? = null

    fun get(key: CodeStyleKey, measurer: () -> TextMeasurer): CodeStyle {
        last?.let { (lastKey, style) -> if (lastKey == key) return style }
        return key.createStyle(measurer()).also { last = key to it }
    }
}

private const val SAMPLE_LENGTH = 100

private fun PrimerColors.styleOf(type: TokenType): SpanStyle = when (type) {
    TokenType.Comment -> SpanStyle(syntax.comment)
    TokenType.Constant -> SpanStyle(syntax.constant)
    TokenType.Entity -> SpanStyle(syntax.entity)
    TokenType.Tag -> SpanStyle(syntax.entityTag)
    TokenType.Keyword -> SpanStyle(syntax.keyword)
    TokenType.String -> SpanStyle(syntax.string)
    TokenType.Regexp -> SpanStyle(syntax.stringRegexp)
    TokenType.Variable -> SpanStyle(syntax.variable)
    TokenType.Heading -> SpanStyle(syntax.markupHeading, fontWeight = FontWeight.Bold)
    TokenType.Bold -> SpanStyle(syntax.markupBold, fontWeight = FontWeight.Bold)
    TokenType.Italic -> SpanStyle(syntax.markupItalic, fontStyle = FontStyle.Italic)
    TokenType.ListMarker -> SpanStyle(syntax.markupList)
    TokenType.Link -> SpanStyle(syntax.constantOtherReferenceLink, textDecoration = TextDecoration.Underline)
    TokenType.Inserted -> SpanStyle(syntax.markupInsertedText, background = syntax.markupInsertedBg)
    TokenType.Deleted -> SpanStyle(syntax.markupDeletedText, background = syntax.markupDeletedBg)
    TokenType.DiffRange -> SpanStyle(syntax.metaDiffRange, fontWeight = FontWeight.Bold)
}

/** A part of a line with a colored background. */
internal class TextMark(val start: Int, val end: Int, val color: Color)

/** The colored [tokens] of a text. The text of a line starts at [offset] in the text they belong to. */
internal class LineTokens(val tokens: TokenList, val offset: Int)

/**
 * The part of [text] between [start] and [end] with its colors. Tabs become spaces, because fonts have no tab stops.
 */
internal fun CodeStyle.format(
    text: String,
    start: Int,
    end: Int,
    tokens: LineTokens?,
    marks: List<TextMark> = emptyList(),
): AnnotatedString = buildAnnotatedString {
    val positions = appendWithSpaces(text, start, end)
    fun position(index: Int): Int = index.coerceIn(start, end).let { positions?.get(it - start) ?: (it - start) }
    if (tokens != null) {
        val list = tokens.tokens
        var index = list.firstEndingAfter(start + tokens.offset)
        while (index < list.size && list.start(index) < end + tokens.offset) {
            addStyle(of(list.type(index)), position(list.start(index) - tokens.offset), position(list.end(index) - tokens.offset))
            index++
        }
    }
    marks.filter { it.end > start && it.start < end }.forEach {
        addStyle(SpanStyle(background = it.color), position(it.start), position(it.end))
    }
}

/** Appends a line and returns the new position of each character, or null if they are the same. */
private fun AnnotatedString.Builder.appendWithSpaces(text: String, start: Int, end: Int): IntArray? {
    val firstTab = text.indexOf('\t', start)
    if (firstTab !in start until end) {
        append(text, start, end)
        return null
    }
    val positions = IntArray(end - start + 1)
    for (index in start until end) {
        positions[index - start] = length
        if (text[index] == '\t') append(" ".repeat(TAB_SIZE - length % TAB_SIZE)) else append(text[index])
    }
    positions[end - start] = length
    return positions
}

/** Lets people change the font size of all code by pinching. For lists that contain [diffFile]s; a [CodeView] does it already. */
@Composable
fun Modifier.pinchToResizeCode(): Modifier {
    val settings = koinInject<AppSettings>()
    return pointerInput(settings) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var size = settings.codeFontSize.value.toFloat()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } < 2) continue
                size = (size * event.calculateZoom()).coerceIn(fontSizes.first.toFloat(), fontSizes.last.toFloat())
                if (size.roundToInt() != settings.codeFontSize.value) settings.codeFontSize.value = size.roundToInt()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}
