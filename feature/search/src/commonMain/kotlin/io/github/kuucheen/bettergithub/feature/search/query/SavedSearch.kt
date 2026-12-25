package io.github.kuucheen.bettergithub.feature.search.query

import io.github.kuucheen.bettergithub.core.navigation.SearchType

/** A search the user made or saved. */
data class SavedSearch(val query: String, val type: SearchType?) {
    fun serialize(): String = "${type?.name.orEmpty()}|$query"

    companion object {
        /** Name of the list in `RecentStore`. */
        const val SAVED = "saved_searches"

        fun parse(text: String): SavedSearch {
            val name = text.substringBefore('|', missingDelimiterValue = "")
            return SavedSearch(text.substringAfter('|'), SearchType.entries.firstOrNull { it.name == name })
        }
    }
}
