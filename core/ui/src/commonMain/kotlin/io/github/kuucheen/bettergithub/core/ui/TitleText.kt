package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import io.github.kuucheen.bettergithub.core.designsystem.NO_LIGATURES
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

private val CODE = Regex("`([^`]+)`")

/** Titles are plain text except that GitHub shows what is between backticks as code. */
@Composable
fun titleText(title: String): AnnotatedString {
    val code = SpanStyle(
        fontFamily = PrimerTheme.typography.mono,
        fontSize = 0.9.em,
        fontFeatureSettings = NO_LIGATURES,
        background = PrimerTheme.colors.background.neutralMuted,
    )
    return remember(title, code) {
        buildAnnotatedString {
            var position = 0
            CODE.findAll(title).forEach { match ->
                append(title.substring(position, match.range.first))
                withStyle(code) { append(match.groupValues[1]) }
                position = match.range.last + 1
            }
            append(title.substring(position))
        }
    }
}
