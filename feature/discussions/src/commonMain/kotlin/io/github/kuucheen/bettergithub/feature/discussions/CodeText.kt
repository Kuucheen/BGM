package io.github.kuucheen.bettergithub.feature.discussions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

private val CODE = Regex("`([^`]+)`")

/** Titles are plain text except that GitHub shows what is between backticks as code. */
@Composable
internal fun codeText(text: String): AnnotatedString {
    val code = SpanStyle(fontFamily = PrimerTheme.typography.mono, background = PrimerTheme.colors.background.neutralMuted)
    return remember(text, code) {
        buildAnnotatedString {
            var position = 0
            CODE.findAll(text).forEach { match ->
                append(text.substring(position, match.range.first))
                withStyle(code) { append(match.groupValues[1]) }
                position = match.range.last + 1
            }
            append(text.substring(position))
        }
    }
}
