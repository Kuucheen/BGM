package io.github.kuucheen.bettergithub.core.markup.html

import kotlin.math.abs
import kotlin.math.roundToInt

/** Reads the notations GitHub shows a color dot for: `#rrggbb`, `rgb(…)` and `hsl(…)`. Returns ARGB, or null if it isn't one. */
internal fun parseCssColor(text: String): Long? {
    val value = text.trim().lowercase()
    return when {
        value.startsWith("#") -> parseHex(value.drop(1))
        value.startsWith("rgb") -> parseArguments(value)?.let { (red, green, blue, alpha) ->
            argb(red.toFloat(255f), green.toFloat(255f), blue.toFloat(255f), alpha.toFloat(1f) * 255f)
        }
        value.startsWith("hsl") -> parseArguments(value)?.let { (hue, saturation, lightness, alpha) ->
            hsl(hue.toFloat(360f), saturation.toFloat(1f), lightness.toFloat(1f), alpha.toFloat(1f))
        }
        else -> null
    }
}

private fun parseHex(digits: String): Long? {
    if (digits.toLongOrNull(16) == null) return null
    val full = if (digits.length <= 4) digits.map { "$it$it" }.joinToString("") else digits
    return when (full.length) {
        6 -> "ff$full".toLong(16)
        8 -> (full.takeLast(2) + full.take(6)).toLong(16)
        else -> null
    }
}

/** Three components and the alpha value, which is optional. */
private fun parseArguments(value: String): List<String>? {
    val arguments = value.substringAfter('(', "").substringBefore(')').split(',', ' ', '/').filter { it.isNotEmpty() }
    val isValid = arguments.size in 3..4 && arguments.all { it.removeSuffix("%").removeSuffix("deg").toFloatOrNull() != null }
    return if (isValid) (arguments + "1").take(4) else null
}

private fun String.toFloat(whole: Float): Float =
    if (endsWith("%")) removeSuffix("%").toFloat() / 100f * whole else removeSuffix("deg").toFloat()

private fun hsl(hue: Float, saturation: Float, lightness: Float, alpha: Float): Long {
    val chroma = (1 - abs(2 * lightness - 1)) * saturation
    val sector = hue.mod(360f) / 60f
    val second = chroma * (1 - abs(sector.mod(2f) - 1))
    val (red, green, blue) = when (sector.toInt()) {
        0 -> Triple(chroma, second, 0f)
        1 -> Triple(second, chroma, 0f)
        2 -> Triple(0f, chroma, second)
        3 -> Triple(0f, second, chroma)
        4 -> Triple(second, 0f, chroma)
        else -> Triple(chroma, 0f, second)
    }
    val base = lightness - chroma / 2
    return argb((red + base) * 255f, (green + base) * 255f, (blue + base) * 255f, alpha * 255f)
}

private fun argb(red: Float, green: Float, blue: Float, alpha: Float): Long =
    listOf(alpha, red, green, blue).fold(0L) { color, part -> (color shl 8) or part.roundToInt().coerceIn(0, 255).toLong() }
