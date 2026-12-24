package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** The small gray line below a title. */
@Composable
internal fun MutedCaption(text: String, maxLines: Int = 1) = Text(
    text = text,
    style = PrimerTheme.typography.caption,
    color = PrimerTheme.colors.foreground.muted,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)
