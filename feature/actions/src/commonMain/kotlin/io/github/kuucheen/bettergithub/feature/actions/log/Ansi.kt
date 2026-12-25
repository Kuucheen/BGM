package io.github.kuucheen.bettergithub.feature.actions.log

/** A terminal color: one of the 256 of the palette, or any other as RGB. */
sealed interface AnsiColor {
    data class Palette(val index: Int) : AnsiColor
    data class Rgb(val rgb: Int) : AnsiColor
}

data class AnsiStyle(
    val foreground: AnsiColor? = null,
    val background: AnsiColor? = null,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val inverse: Boolean = false,
    /** Address of a terminal hyperlink. */
    val link: String? = null,
)

data class AnsiSpan(val start: Int, val end: Int, val style: AnsiStyle)

/** Text without escape codes, and how its parts look. */
data class AnsiText(val text: String, val spans: List<AnsiSpan>)

private const val ESCAPE = '\u001B'
private const val BELL = '\u0007'

/**
 * Interprets the escape codes in one line of terminal output. Colors and text styles become spans, everything else,
 * such as moving the cursor, has no meaning in a log and is dropped.
 */
fun parseAnsi(line: String): AnsiText {
    val source = line.afterLastReturn()
    if (ESCAPE !in source) return AnsiText(source, emptyList())
    val text = StringBuilder(source.length)
    val spans = mutableListOf<AnsiSpan>()
    var style = AnsiStyle()
    var spanStart = 0
    fun switchTo(next: AnsiStyle) {
        if (next == style) return
        if (style != AnsiStyle() && text.length > spanStart) spans += AnsiSpan(spanStart, text.length, style)
        style = next
        spanStart = text.length
    }
    var index = 0
    while (index < source.length) {
        val char = source[index]
        if (char != ESCAPE) {
            text.append(char)
            index++
            continue
        }
        when (source.getOrNull(index + 1)) {
            '[' -> {
                val end = source.indexOfFirst(index + 2) { it in '@'..'~' }
                if (end < source.length && source[end] == 'm') switchTo(style.apply(source.substring(index + 2, end)))
                index = end + 1
            }
            ']' -> {
                val end = source.indexOfFirst(index + 2) { it == BELL || it == ESCAPE }
                source.substring(index + 2, end).hyperlink()?.let { switchTo(style.copy(link = it.ifEmpty { null })) }
                index = if (source.getOrNull(end) == ESCAPE) end + 2 else end + 1
            }
            '(', ')' -> index += 3
            else -> index += 2
        }
    }
    switchTo(AnsiStyle())
    return AnsiText(text.toString(), spans)
}

/** Progress bars return to the start of the line and overwrite it, so only the last version is visible. */
private fun String.afterLastReturn(): String {
    if ('\r' !in this) return this
    return split('\r').lastOrNull { it.isNotEmpty() }.orEmpty()
}

private inline fun String.indexOfFirst(from: Int, matches: (Char) -> Boolean): Int {
    for (index in from until length) if (matches(this[index])) return index
    return length
}

/** The address in `8;parameters;address`, empty where the link ends, and null for other commands. */
private fun String.hyperlink(): String? = if (startsWith("8;")) substringAfter(';').substringAfter(';', "") else null

private fun AnsiStyle.apply(parameters: String): AnsiStyle {
    val codes = parameters.split(';', ':').map { it.toIntOrNull() ?: 0 }
    var style = this
    var index = 0
    while (index < codes.size) {
        val code = codes[index]
        if (code == 38 || code == 48) {
            val (color, used) = extendedColor(codes, index + 1)
            if (color != null) style = if (code == 38) style.copy(foreground = color) else style.copy(background = color)
            index += used
        } else {
            style = style.apply(code)
        }
        index++
    }
    return style
}

private fun AnsiStyle.apply(code: Int): AnsiStyle = when (code) {
    0 -> AnsiStyle(link = link)
    1 -> copy(bold = true)
    2 -> copy(dim = true)
    3 -> copy(italic = true)
    4 -> copy(underline = true)
    7 -> copy(inverse = true)
    9 -> copy(strikethrough = true)
    22 -> copy(bold = false, dim = false)
    23 -> copy(italic = false)
    24 -> copy(underline = false)
    27 -> copy(inverse = false)
    29 -> copy(strikethrough = false)
    in 30..37 -> copy(foreground = AnsiColor.Palette(code - 30))
    39 -> copy(foreground = null)
    in 40..47 -> copy(background = AnsiColor.Palette(code - 40))
    49 -> copy(background = null)
    in 90..97 -> copy(foreground = AnsiColor.Palette(code - 90 + 8))
    in 100..107 -> copy(background = AnsiColor.Palette(code - 100 + 8))
    else -> this
}

/** Reads `5;index` or `2;red;green;blue`. Returns the color and how many codes it took. */
private fun extendedColor(codes: List<Int>, from: Int): Pair<AnsiColor?, Int> = when (codes.getOrNull(from)) {
    5 -> codes.getOrNull(from + 1)?.takeIf { it in 0..255 }?.let { AnsiColor.Palette(it) } to 2
    2 -> {
        val parts = codes.drop(from + 1).take(3)
        val color = if (parts.size == 3 && parts.all { it in 0..255 }) AnsiColor.Rgb(
            parts[0] shl 16 or (parts[1] shl 8) or parts[2],
        ) else null
        color to 4
    }
    else -> null to 1
}

/** RGB value of the colors 16 to 255: a cube with six steps for each channel, followed by 24 grays. */
fun paletteRgb(index: Int): Int {
    if (index >= 232) return (8 + (index - 232) * 10).let { it shl 16 or (it shl 8) or it }
    fun channel(step: Int) = if (step == 0) 0 else 55 + step * 40
    val cube = index - 16
    return channel(cube / 36) shl 16 or (channel(cube / 6 % 6) shl 8) or channel(cube % 6)
}
