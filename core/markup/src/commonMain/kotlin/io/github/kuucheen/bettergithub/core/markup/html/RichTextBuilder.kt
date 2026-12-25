package io.github.kuucheen.bettergithub.core.markup.html

/** Collects the text, styles and images of one paragraph and treats white space the way browsers do. */
internal class RichTextBuilder(private val preserveSpace: Boolean = false) {
    private val text = StringBuilder()
    private val spans = mutableListOf<Span>()
    private val objects = mutableListOf<InlineObject>()

    /** Where the current line starts. */
    private var lineStart = 0

    fun append(value: String, preserveSpace: Boolean = this.preserveSpace) {
        if (preserveSpace) appendPreserving(value) else appendCollapsing(value)
    }

    fun append(value: InlineObject) {
        text.append(OBJECT_CHAR)
        objects += value
    }

    fun lineBreak() {
        if (!preserveSpace) dropTrailingSpaces()
        startLine()
    }

    fun styled(style: InlineStyle, content: () -> Unit) {
        // Reserves the place in front of nested styles, which have to override this one.
        val index = spans.size
        val start = text.length
        spans += Span(start, start, style)
        content()
        spans[index] = trimmed(Span(start, text.length, style))
    }

    fun build(): RichText {
        val length = if (preserveSpace) text.length else text.trimEnd().length
        val visible = spans.mapNotNull { span -> span.copy(end = minOf(span.end, length)).takeIf { it.start < it.end } }
        return RichText(text.substring(0, length), visible, objects.toList())
    }

    private fun appendCollapsing(value: String) {
        value.forEach { char ->
            if (char == OBJECT_CHAR) {
                return@forEach
            } else if (!char.isCollapsible()) {
                text.append(char)
            } else if (text.isNotEmpty() && !text.last().isCollapsible()) {
                text.append(' ')
            }
        }
    }

    private fun appendPreserving(value: String) {
        value.forEach { char ->
            when (char) {
                '\t' -> repeat(TAB_SIZE - (text.length - lineStart) % TAB_SIZE) { text.append(' ') }
                '\n' -> startLine()
                // The other one stands for images, of which there would be too few.
                '\r', OBJECT_CHAR -> Unit
                else -> text.append(char)
            }
            if (text.length - lineStart >= LONGEST_LINE) startLine()
        }
    }

    private fun startLine() {
        text.append('\n')
        lineStart = text.length
    }

    private fun dropTrailingSpaces() {
        while (text.isNotEmpty() && text.last() == ' ') text.deleteAt(text.length - 1)
    }

    /** Keeps underlines off the spaces around a link. */
    private fun trimmed(span: Span): Span {
        if (span.style !is InlineStyle.Link) return span
        var (start, end) = span
        while (start < end && text[start].isCollapsible()) start++
        while (end > start && text[end - 1].isCollapsible()) end--
        return span.copy(start = start, end = end)
    }

    private fun Char.isCollapsible() = this == ' ' || this == '\n' || this == '\t' || this == '\r' || this == '\u000C'

    private companion object {
        const val TAB_SIZE = 4

        /** Code isn't wrapped, and lines that are much longer can't be laid out. */
        const val LONGEST_LINE = 2_000
    }
}

/** Separates lines that only consist of images, which are laid out as a row, from lines of text. */
internal fun RichText.toParts(): List<TextPart> {
    if (images.all { it.isEmoji }) return if (isBlank) emptyList() else listOf(TextPart.Words(trimmedSlice(0, text.length)))
    val parts = mutableListOf<TextPart>()
    var wordsStart = 0
    var lineStart = 0

    fun flushWords(end: Int) {
        val words = trimmedSlice(wordsStart, maxOf(wordsStart, end))
        if (words.text.isNotEmpty()) parts += TextPart.Words(words)
    }
    while (lineStart <= text.length) {
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val line = slice(lineStart, lineEnd)
        val leading = line.leadingImages()
        if (leading > 0) {
            flushWords(lineStart)
            val images = line.images.take(leading)
            val floats = images.map { it.float }.distinct()
            parts += TextPart.Images(images, floats.singleOrNull())
            wordsStart = lineStart + line.objectPositions()[leading - 1] + 1
        }
        lineStart = lineEnd + 1
    }
    flushWords(text.length)
    return parts
}

/** How many images at the start of this line get a row of their own: all if there is no text, otherwise only floating ones. */
private fun RichText.leadingImages(): Int {
    val isOnlyImages = objects.isNotEmpty() && images.size == objects.size && images.none { it.isEmoji } &&
        text.all { it == OBJECT_CHAR || it.isWhitespace() }
    if (isOnlyImages) return images.size
    val beforeText = text.takeWhile { it == OBJECT_CHAR || it.isWhitespace() }.count { it == OBJECT_CHAR }
    return objects.take(beforeText).takeWhile { it is InlineImage && it.float != null }.size
}
