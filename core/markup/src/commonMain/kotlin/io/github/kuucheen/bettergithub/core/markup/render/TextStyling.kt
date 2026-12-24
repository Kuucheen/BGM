package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.designsystem.generated.SyntaxColors
import io.github.kuucheen.bettergithub.core.markup.html.InlineStyle
import io.github.kuucheen.bettergithub.core.markup.html.OBJECT_CHAR
import io.github.kuucheen.bettergithub.core.markup.html.RichText
import io.github.kuucheen.bettergithub.core.markup.html.SyntaxToken

/** Size of inline code compared to the text around it. */
internal const val CODE_SCALE = 0.85f
internal const val KEY_SCALE = 0.75f

/** Space at both ends of inline code and keys, compared to their font size. */
internal const val BOX_PADDING = 0.35f

/** Keeps `-->` and the like as they were written. Without quotes, because Skia ignores quoted names. */
internal const val NO_LIGATURES = "calt 0"

/** The parts of a theme that text depends on. */
@Immutable
internal data class TextPalette(val colors: PrimerColors, val mono: FontFamily, val changedWord: Color = Color.Unspecified)

/** Turns the text into what Compose draws. Images and color swatches get their position in [RichText.objects] as id. */
internal fun RichText.toAnnotatedString(palette: TextPalette, onLink: (String) -> Unit): AnnotatedString {
    val builder = AnnotatedString.Builder(text.length)
    var objectCount = 0
    var written = 0
    text.forEachIndexed { index, char ->
        if (char == OBJECT_CHAR && objectCount < objects.size) {
            builder.append(text, written, index)
            builder.appendInlineContent("${objectCount++}", OBJECT_CHAR.toString())
            written = index + 1
        }
    }
    builder.append(text, written, text.length)
    spans.forEach { span ->
        spanStyle(span.style, palette)?.let { builder.addStyle(it, span.start, span.end) }
        when (val style = span.style) {
            is InlineStyle.Link -> {
                val isOnlyImage = text.substring(span.start, span.end).all { it == OBJECT_CHAR || it.isWhitespace() }
                if (isOnlyImage) builder.addStyle(SpanStyle(textDecoration = TextDecoration.None), span.start, span.end)
                builder.addLink(linkTo(style.href, palette.colors, onLink), span.start, span.end)
            }
            is InlineStyle.Mention -> builder.addLink(linkTo(style.href, palette.colors, onLink), span.start, span.end)
            InlineStyle.Code, InlineStyle.Keyboard -> {
                // Letter spacing makes room for the box without adding characters, which would end up in copied text.
                if (span.start > 0) builder.addStyle(SpanStyle(letterSpacing = BOX_PADDING.em), span.start - 1, span.start)
                builder.addStyle(SpanStyle(letterSpacing = BOX_PADDING.em), span.end - 1, span.end)
            }
            else -> Unit
        }
    }
    return builder.toAnnotatedString()
}

private fun linkTo(href: String, colors: PrimerColors, onLink: (String) -> Unit) = LinkAnnotation.Clickable(
    tag = href,
    styles = TextLinkStyles(pressedStyle = SpanStyle(background = colors.control.transparentPressed)),
    linkInteractionListener = { onLink(href) },
)

private fun spanStyle(style: InlineStyle, palette: TextPalette): SpanStyle? = when (style) {
    InlineStyle.Bold -> SpanStyle(fontWeight = FontWeight.SemiBold)
    InlineStyle.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
    InlineStyle.Strikethrough -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    InlineStyle.Underline -> SpanStyle(textDecoration = TextDecoration.Underline)
    InlineStyle.Code, InlineStyle.Monospace ->
        SpanStyle(fontFamily = palette.mono, fontSize = CODE_SCALE.em, fontFeatureSettings = NO_LIGATURES)
    InlineStyle.Keyboard -> SpanStyle(fontFamily = palette.mono, fontSize = KEY_SCALE.em)
    InlineStyle.Subscript -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = KEY_SCALE.em)
    InlineStyle.Superscript -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = KEY_SCALE.em)
    InlineStyle.Highlight -> SpanStyle(background = palette.colors.background.attentionMuted)
    InlineStyle.Small -> SpanStyle(fontSize = CODE_SCALE.em)
    InlineStyle.Math -> SpanStyle(fontFamily = palette.mono, fontSize = CODE_SCALE.em, fontStyle = FontStyle.Italic)
    InlineStyle.ChangedWord -> SpanStyle(background = palette.changedWord)
    is InlineStyle.Link -> SpanStyle(color = palette.colors.foreground.link, textDecoration = TextDecoration.Underline)
    is InlineStyle.Mention -> SpanStyle(color = palette.colors.foreground.default, fontWeight = FontWeight.SemiBold)
    is InlineStyle.Syntax -> syntaxStyle(style.token, palette.colors.syntax)
}

private fun syntaxStyle(token: SyntaxToken, colors: SyntaxColors): SpanStyle = when (token) {
    SyntaxToken.Comment -> SpanStyle(color = colors.comment)
    SyntaxToken.Constant -> SpanStyle(color = colors.constant)
    SyntaxToken.Entity -> SpanStyle(color = colors.entity)
    SyntaxToken.EntityTag -> SpanStyle(color = colors.entityTag)
    SyntaxToken.Keyword -> SpanStyle(color = colors.keyword)
    SyntaxToken.String -> SpanStyle(color = colors.string)
    SyntaxToken.Variable -> SpanStyle(color = colors.variable)
    SyntaxToken.Import -> SpanStyle(color = colors.storageModifierImport)
    SyntaxToken.Unmatched -> SpanStyle(color = colors.bracketHighlighterUnmatched)
    SyntaxToken.Illegal -> SpanStyle(color = colors.invalidIllegalText, background = colors.invalidIllegalBg)
    SyntaxToken.CarriageReturn -> SpanStyle(color = colors.carriageReturnText, background = colors.carriageReturnBg)
    SyntaxToken.RegexpEscape -> SpanStyle(color = colors.stringRegexp, fontWeight = FontWeight.SemiBold)
    SyntaxToken.MarkupList -> SpanStyle(color = colors.markupList)
    SyntaxToken.MarkupHeading -> SpanStyle(color = colors.markupHeading, fontWeight = FontWeight.SemiBold)
    SyntaxToken.MarkupItalic -> SpanStyle(color = colors.markupItalic, fontStyle = FontStyle.Italic)
    SyntaxToken.MarkupBold -> SpanStyle(color = colors.markupBold, fontWeight = FontWeight.SemiBold)
    SyntaxToken.MarkupDeleted -> SpanStyle(color = colors.markupDeletedText, background = colors.markupDeletedBg)
    SyntaxToken.MarkupInserted -> SpanStyle(color = colors.markupInsertedText, background = colors.markupInsertedBg)
    SyntaxToken.MarkupChanged -> SpanStyle(color = colors.markupChangedText, background = colors.markupChangedBg)
    SyntaxToken.MarkupIgnored -> SpanStyle(color = colors.markupIgnoredText, background = colors.markupIgnoredBg)
    SyntaxToken.DiffRange -> SpanStyle(color = colors.metaDiffRange, fontWeight = FontWeight.SemiBold)
    SyntaxToken.Bracket -> SpanStyle(color = colors.bracketHighlighterAngle)
    SyntaxToken.GutterMark -> SpanStyle(color = colors.sublimeLinterGutterMark)
    SyntaxToken.ReferenceLink -> SpanStyle(color = colors.constantOtherReferenceLink, textDecoration = TextDecoration.Underline)
}
