package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.ui.geometry.Size
import io.github.kuucheen.bettergithub.core.markup.html.ImageLength
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage

/** Compose refuses to lay out anything that is much taller. */
private const val TALLEST_IMAGE = 20_000f

/** The address for the current theme, or null if the image only belongs to the other one. */
internal fun InlineImage.urlFor(isDark: Boolean): String? = if (isDark) darkUrl else lightUrl

/**
 * How large browsers would show this image, in dp. [natural] is the size of the file, if it is known already.
 * Returns null if there is no way to tell yet.
 */
internal fun InlineImage.displaySize(natural: Size?, maxWidth: Float): Size? {
    val givenWidth = when (width) {
        is ImageLength.Pixels -> width.value
        is ImageLength.Fraction -> width.value * maxWidth
        null -> null
    }
    val givenHeight = (height as? ImageLength.Pixels)?.value
    val ratio = natural?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width / it.height }
    val size = when {
        givenWidth != null && givenHeight != null -> Size(givenWidth, givenHeight)
        ratio == null -> return null
        givenWidth != null -> Size(givenWidth, givenWidth / ratio)
        givenHeight != null -> Size(givenHeight * ratio, givenHeight)
        else -> natural
    }
    val shown = if (size.width <= maxWidth) size else Size(maxWidth, size.height * maxWidth / size.width)
    return shown.copy(height = shown.height.coerceAtMost(TALLEST_IMAGE))
}
