package io.github.kuucheen.bettergithub.feature.discussions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.CategoryFields

/** A category of discussions. Those with [isAnswerable] are for questions, where one comment can be chosen as the answer. */
@Immutable
data class CategoryUi(
    val id: String,
    val name: String,
    val slug: String,
    val emoji: Emoji,
    val description: String?,
    val isAnswerable: Boolean,
) {
    /** The API doesn't tell what a category is for, but the one for polls is called like that everywhere. */
    val isForPolls: Boolean get() = slug == "polls"
}

internal fun CategoryFields.toUi() = CategoryUi(id, name, slug, parseEmoji(emojiHTML), description?.ifBlank { null }, isAnswerable)

/** GitHub has a few emojis of its own, such as `:shipit:`, which are images. */
@Immutable
sealed interface Emoji {
    data class Character(val text: String) : Emoji

    data class Image(val url: String) : Emoji
}

private val IMAGE = Regex("""<img[^>]*\ssrc="([^"]+)"""")
private val TAG = Regex("<[^>]+>")

internal fun parseEmoji(html: String): Emoji =
    IMAGE.find(html)?.let { Emoji.Image(it.groupValues[1]) } ?: Emoji.Character(html.replace(TAG, "").trim())

@Composable
internal fun CategoryEmoji(emoji: Emoji, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    // Follows the size of the box instead of the font size of the system, so that the emoji is never cut off.
    val fontSize = with(LocalDensity.current) { (size * 0.8f).toSp() }
    when (emoji) {
        is Emoji.Image -> AsyncImage(emoji.url, null, modifier.size(size))
        is Emoji.Character -> Box(modifier.size(size), Alignment.Center) {
            val style = PrimerTheme.typography.bodySmall.copy(fontSize = fontSize, lineHeight = fontSize)
            Text(emoji.text, style = style, maxLines = 1, softWrap = false)
        }
    }
}
