package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.runtime.Immutable

/** An emoji GitHub knows. [characters] is null for its own ones, such as `:octocat:`, which are images. */
@Immutable
internal data class Emoji(val name: String, val imageUrl: String, val characters: String?)

/** [addresses] is what `GET /emojis` returns: names and images, whose file names are the code points of the emoji. */
internal fun emojiFrom(addresses: Map<String, String>): List<Emoji> = addresses.map { (name, url) ->
    val codes = url.substringAfter("/unicode/", "").substringBefore('.').split('-').mapNotNull { it.toIntOrNull(16) }
    Emoji(name, url, if (codes.isEmpty()) null else codes.joinToString("") { it.toCharacters() })
}

/** Names that start with [query] come first. */
internal fun List<Emoji>.matching(query: String, limit: Int): List<Emoji> {
    val lowerCase = query.lowercase()
    return filter { lowerCase in it.name }.sortedWith(compareBy({ !it.name.startsWith(lowerCase) }, { it.name.length })).take(limit)
}

private fun Int.toCharacters(): String = if (this < FIRST_SUPPLEMENTARY) {
    toChar().toString()
} else {
    val offset = this - FIRST_SUPPLEMENTARY
    charArrayOf((0xD800 + (offset shr 10)).toChar(), (0xDC00 + (offset and 0x3FF)).toChar()).concatToString()
}

private const val FIRST_SUPPLEMENTARY = 0x10000
