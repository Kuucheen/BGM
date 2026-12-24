package io.github.kuucheen.bettergithub.core.markup.html

import androidx.compose.runtime.Immutable

/** Stands for an [InlineObject] inside [RichText.text]. */
internal const val OBJECT_CHAR = '\uFFFC'

/** Text with formatting that doesn't know colors yet, so it can be prepared in the background and used by every theme. */
@Immutable
internal class RichText(
    val text: String,
    /** Outer styles come before the ones nested inside them. */
    val spans: List<Span> = emptyList(),
    val objects: List<InlineObject> = emptyList(),
) {
    val isBlank: Boolean get() = text.isBlank()

    val images: List<InlineImage> get() = objects.mapNotNull { it as? InlineImage }

    /** The text a person would read, for headings and screen readers. */
    val plainText: String
        get() = if (objects.isEmpty()) {
            text
        } else {
            buildString {
                val remaining = objects.iterator()
                text.forEach { char ->
                    val isObject = char == OBJECT_CHAR && remaining.hasNext()
                    if (isObject) append((remaining.next() as? InlineImage)?.alt.orEmpty()) else append(char)
                }
            }
        }

    fun slice(start: Int, end: Int): RichText = RichText(
        text = text.substring(start, end),
        spans = spans.mapNotNull { span ->
            val from = maxOf(span.start, start)
            val to = minOf(span.end, end)
            if (from < to) Span(from - start, to - start, span.style) else null
        },
        objects = objectsBetween(start, end),
    )

    /** [slice] without the white space at both ends. */
    fun trimmedSlice(start: Int, end: Int): RichText {
        var from = start
        var to = end
        while (from < to && text[from].isWhitespace()) from++
        while (to > from && text[to - 1].isWhitespace()) to--
        return slice(from, to)
    }

    private fun objectsBetween(start: Int, end: Int): List<InlineObject> {
        if (objects.isEmpty()) return objects
        val before = text.substring(0, start).count { it == OBJECT_CHAR }
        val inside = text.substring(start, end).count { it == OBJECT_CHAR }
        return objects.subList(before, before + inside)
    }

    /** The position of every object in [text], in the order of [objects]. */
    fun objectPositions(): List<Int> = text.indices.filter { text[it] == OBJECT_CHAR }.take(objects.size)
}

@Immutable
internal data class Span(val start: Int, val end: Int, val style: InlineStyle)

@Immutable
internal sealed interface InlineStyle {
    data object Bold : InlineStyle
    data object Italic : InlineStyle
    data object Strikethrough : InlineStyle
    data object Underline : InlineStyle
    data object Code : InlineStyle
    data object Keyboard : InlineStyle
    data object Subscript : InlineStyle
    data object Superscript : InlineStyle
    data object Highlight : InlineStyle
    data object Small : InlineStyle
    data object Monospace : InlineStyle
    data object Math : InlineStyle

    /** The part of a line that differs in a suggested change. */
    data object ChangedWord : InlineStyle

    /** [href] is absolute, or starts with `#` when it points into the document. */
    data class Link(val href: String) : InlineStyle

    /** A person or team, which GitHub writes in bold instead of the link color. */
    data class Mention(val href: String) : InlineStyle

    data class Syntax(val token: SyntaxToken) : InlineStyle
}

/** Something inside a line of text that isn't text. */
@Immutable
internal sealed interface InlineObject

/** The dot GitHub adds behind color codes. [argb] is opaque unless the code has an alpha channel. */
@Immutable
internal data class ColorSwatch(val argb: Long) : InlineObject

@Immutable
internal data class InlineImage(
    /** Address in light themes, or null for images that only belong to dark ones. */
    val lightUrl: String?,
    /** Address in dark themes, or null for images that only belong to light ones. */
    val darkUrl: String?,
    val alt: String,
    val width: ImageLength? = null,
    val height: ImageLength? = null,
    /** Where a tap leads. Null shows the image itself. */
    val link: String? = null,
    /** Set for images that text would flow around on a wide screen. */
    val float: Align? = null,
    val isEmoji: Boolean = false,
) : InlineObject

@Immutable
internal sealed interface ImageLength {
    data class Pixels(val value: Float) : ImageLength

    data class Fraction(val value: Float) : ImageLength
}

internal enum class Align { Start, Center, End }
