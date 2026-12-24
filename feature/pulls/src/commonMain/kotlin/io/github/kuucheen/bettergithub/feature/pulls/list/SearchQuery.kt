package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.runtime.Immutable

/**
 * A search in GitHub's syntax, such as `is:open label:"help wanted" crash`, split into its [terms].
 *
 * The filter bar and the text field both work on this, so they always say the same.
 */
@Immutable
data class SearchQuery(val terms: List<String>) {

    override fun toString(): String = terms.joinToString(" ")

    /** The values of all terms with this [qualifier], such as `label`, without their quotes. */
    fun values(qualifier: String): List<String> =
        terms.filter { it.startsWith("$qualifier:", ignoreCase = true) }.map { it.substringAfter(':').trim('"') }

    fun value(qualifier: String): String? = values(qualifier).firstOrNull()

    operator fun contains(term: String): Boolean = terms.any { it.equals(term, ignoreCase = true) }

    /** Replaces all terms with this [qualifier] by the given [values]. */
    fun with(qualifier: String, values: Collection<String>): SearchQuery =
        SearchQuery(terms.filterNot { it.startsWith("$qualifier:", ignoreCase = true) } + values.map { "$qualifier:${it.quoted()}" })

    fun with(qualifier: String, value: String?): SearchQuery = with(qualifier, listOfNotNull(value))

    fun without(term: String): SearchQuery = SearchQuery(terms.filterNot { it.equals(term, ignoreCase = true) })

    operator fun plus(term: String): SearchQuery = if (term in this) this else SearchQuery(terms + term)

    /** Words that are searched for, as opposed to filters. */
    val hasText: Boolean get() = terms.any { ':' !in it }

    companion object {
        private val TERM = Regex("""(?:[^\s"]|"[^"]*"?)+""")

        fun parse(text: String): SearchQuery = SearchQuery(TERM.findAll(text).map { it.value }.toList())

        private fun String.quoted() = if (any { it.isWhitespace() }) "\"$this\"" else this
    }
}
