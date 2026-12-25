package io.github.kuucheen.bettergithub.core.network

/** One page of a REST or GraphQL list. Pass [nextCursor] back to load the following page. */
data class Page<T>(
    val items: List<T>,
    val nextCursor: String?,
    val totalCount: Int? = null,
) {
    fun <R> map(transform: (T) -> R): Page<R> = Page(items.map(transform), nextCursor, totalCount)

    fun <R : Any> mapNotNull(transform: (T) -> R?): Page<R> = Page(items.mapNotNull(transform), nextCursor, totalCount)

    companion object {
        fun <T> empty(): Page<T> = Page(emptyList(), null, 0)
    }
}

/** A value that may come from the disk cache. [isFresh] is false for cached values. */
data class Cached<T>(val value: T, val isFresh: Boolean)

private val NEXT_LINK = Regex("""<([^>]*)>[^<]*rel="next"""")

/** Finds the page number of the `rel="next"` entry in a REST `Link` header, or the cursor for cursor based endpoints. */
internal fun nextPageFrom(linkHeader: String?): String? {
    // Addresses can contain commas themselves, so the header can't simply be split at them.
    val next = linkHeader?.let { NEXT_LINK.find(it) }?.groupValues?.get(1) ?: return null
    val query = next.substringAfter('?', "")
    val parameters = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
    return parameters["page"] ?: parameters["after"]?.let { "after:$it" } ?: parameters["cursor"]?.let { "cursor:$it" }
}
