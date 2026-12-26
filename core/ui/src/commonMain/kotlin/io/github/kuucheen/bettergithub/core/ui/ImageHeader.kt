package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.ui.geometry.Size

/**
 * The size that browsers give an image, in dp. The first few thousand [bytes] of the file are usually enough.
 * Returns null if they aren't, and for files that don't say how large they are.
 */
fun imageSizeOf(bytes: ByteArray): Size? = try {
    val header = ImageHeader(bytes)
    when {
        header.has("\u0089PNG", at = 0) -> header.png()
        header.has("GIF8", at = 0) -> header.gif()
        header.has("RIFF", at = 0) && header.has("WEBP", at = 8) -> header.webp()
        header.has("\u00FF\u00D8", at = 0) -> header.jpeg()
        else -> svgSize(bytes.decodeToString())
    }?.takeIf { it.width > 0 && it.height > 0 }
} catch (_: IndexOutOfBoundsException) {
    null
}

/** Reads numbers at the places where the formats have them. */
private class ImageHeader(private val bytes: ByteArray) {
    fun has(text: String, at: Int) = text.indices.all { byte(at + it) == text[it].code }

    fun png() = Size(big(16, 4).toFloat(), big(20, 4).toFloat())

    fun gif() = Size(little(6, 2).toFloat(), little(8, 2).toFloat())

    fun webp(): Size? = when {
        has("VP8X", at = 12) -> Size(little(24, 3) + 1f, little(27, 3) + 1f)
        has("VP8L", at = 12) -> little(21, 4).let { Size((it and 0x3FFF) + 1f, (it shr 14 and 0x3FFF) + 1f) }
        has("VP8 ", at = 12) -> Size((little(26, 2) and 0x3FFF).toFloat(), (little(28, 2) and 0x3FFF).toFloat())
        else -> null
    }

    /** The size comes after an unknown number of other segments, one of which can say that the picture has to be turned. */
    fun jpeg(): Size? {
        var start = 2
        var isTurned = false
        while (byte(start) == 0xFF) {
            val kind = byte(start + 1)
            when (kind) {
                0xFF -> {
                    start++
                    continue
                }
                0xE1 -> if (has("Exif", at = start + 4)) isTurned = isTurned(tiff = start + 10)
                0xDA -> return null
                in JPEG_FRAMES -> {
                    val size = Size(big(start + 7, 2).toFloat(), big(start + 5, 2).toFloat())
                    return if (isTurned) Size(size.height, size.width) else size
                }
            }
            start += 2 + big(start + 2, 2)
        }
        return null
    }

    private fun isTurned(tiff: Int): Boolean {
        val read = if (has("II", at = tiff)) ::little else ::big
        val directory = tiff + read(tiff + 4, 4)
        val entries = List(read(directory, 2)) { directory + 2 + it * 12 }
        return entries.any { read(it, 2) == EXIF_ORIENTATION && read(it + 8, 2) in 5..8 }
    }

    private fun byte(at: Int): Int = bytes[at].toInt() and 0xFF

    private fun big(at: Int, length: Int): Int = (0..<length).fold(0) { number, i -> (number shl 8) or byte(at + i) }

    private fun little(at: Int, length: Int): Int = (0..<length).fold(0) { number, i -> number or (byte(at + i) shl (8 * i)) }

    private companion object {
        /** Everything from C0 to CF, except for tables. */
        val JPEG_FRAMES = (0xC0..0xCF) - setOf(0xC4, 0xC8, 0xCC)
        const val EXIF_ORIENTATION = 0x0112
    }
}

private fun svgSize(text: String): Size? {
    val tag = SVG_TAG.find(text)?.value ?: return null
    val width = svgLength(tag, "width")
    val height = svgLength(tag, "height")
    val box = svgAttribute(tag, "viewBox")?.trim()?.split(SVG_SEPARATOR)?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 4 }
    val ratio = box?.let { it[2] / it[3] }?.takeIf { it.isFinite() && it > 0 }
    return when {
        width != null && height != null -> Size(width, height)
        ratio == null -> null
        width != null -> Size(width, width / ratio)
        height != null -> Size(height * ratio, height)
        else -> null
    }
}

/** Lengths in percent depend on the page around the image. */
private fun svgLength(tag: String, name: String): Float? = svgAttribute(tag, name)?.trim()?.removeSuffix("px")?.toFloatOrNull()

private fun svgAttribute(tag: String, name: String): String? =
    Regex("""\s$name\s*=\s*(?:"([^"]*)"|'([^']*)')""").find(tag)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

private val SVG_TAG = Regex("""<svg\s[^>]*>""")
private val SVG_SEPARATOR = Regex("""[\s,]+""")
