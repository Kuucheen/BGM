package io.github.kuucheen.bettergithub.core.code

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import io.github.kuucheen.bettergithub.core.code.syntax.TokenList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Text fields lay out everything they contain at once, which gets slow with many styles. */
private const val MAX_COLORED_LENGTH = 100_000

/**
 * The syntax colors of [code] while it is being typed. They are found in the background. Until then, the colors of the text before
 * the last key press are moved to where they belong now.
 */
@Composable
fun rememberCodeColors(code: String, fileName: String): List<AnnotatedString.Range<SpanStyle>> {
    val style = rememberCodeStyle()
    var colored by remember(fileName) { mutableStateOf(ColoredCode("", emptyList())) }
    LaunchedEffect(code, fileName, style) {
        colored = withContext(Dispatchers.Default) {
            val language = if (code.length <= MAX_COLORED_LENGTH) languageOfFile(fileName, code) else null
            ColoredCode(code, language?.let { tokensOf(code, it.grammar).colors(style) }.orEmpty())
        }
    }
    return remember(colored, code) { colored.movedTo(code) }
}

private fun TokenList.colors(style: CodeStyle) = List(size) { AnnotatedString.Range(style.of(type(it)), start(it), end(it)) }

internal class ColoredCode(private val text: String, private val colors: List<AnnotatedString.Range<SpanStyle>>) {
    fun movedTo(newText: String): List<AnnotatedString.Range<SpanStyle>> {
        if (text == newText || colors.isEmpty()) return colors
        val same = text.commonPrefixWith(newText).length
        val sameAtEnd = text.substring(same).commonSuffixWith(newText.substring(same)).length
        val changedUntil = text.length - sameAtEnd
        val moved = newText.length - text.length
        return colors.mapNotNull { range ->
            val start = if (range.start >= changedUntil) range.start + moved else range.start.coerceAtMost(same)
            val end = if (range.end >= changedUntil) range.end + moved else range.end.coerceAtMost(same)
            if (start < end) range.copy(start = start, end = end) else null
        }
    }
}
