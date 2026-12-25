package io.github.kuucheen.bettergithub.feature.search.query

/** A word, a quoted phrase, or a qualifier such as `language:kotlin` or `-label:bug`. */
sealed interface SearchPart {
    data class Text(val text: String) : SearchPart {
        override fun toString() = text
    }

    /** [value] has no quotes around it, except when it is a list such as `"bug","good first issue"`. */
    data class Qualifier(val name: String, val value: String, val excluded: Boolean = false) : SearchPart {
        override fun toString() = buildString {
            if (excluded) append('-')
            append(name).append(':')
            if ('"' !in value && value.any { it.isWhitespace() }) append('"').append(value).append('"') else append(value)
        }
    }
}

/** A search in GitHub's syntax, taken apart in the order it was typed. [toString] is the text to search for. */
data class SearchQuery(val parts: List<SearchPart> = emptyList()) {
    val qualifiers: List<SearchPart.Qualifier> get() = parts.filterIsInstance<SearchPart.Qualifier>()

    /** What is searched for, without the qualifiers. */
    val text: String get() = parts.filterIsInstance<SearchPart.Text>().joinToString(" ") { it.text }

    val isBlank: Boolean get() = parts.isEmpty()

    fun value(name: String): String? = qualifiers.firstOrNull { it.name == name && !it.excluded }?.value

    /** Puts [added] in the place of the first qualifier that [replaced] matches, and removes all others it matches. */
    fun replace(added: List<SearchPart.Qualifier>, replaced: (SearchPart.Qualifier) -> Boolean): SearchQuery {
        val index = parts.indexOfFirst { it is SearchPart.Qualifier && replaced(it) }
        val rest = parts.filterNot { it is SearchPart.Qualifier && replaced(it) }
        if (index < 0) return SearchQuery(rest + added)
        return SearchQuery(rest.take(index) + added + rest.drop(index))
    }

    fun without(vararg names: String): SearchQuery = replace(emptyList()) { it.name in names }

    fun withText(text: String): SearchQuery = SearchQuery(parse(text).parts + qualifiers)

    override fun toString(): String = parts.joinToString(" ")

    companion object {
        private val qualifierPattern = Regex("""(-?)([A-Za-z][A-Za-z-]*):(.+)""")

        fun parse(text: String): SearchQuery = SearchQuery(splitOutsideQuotes(text).map(::parsePart))

        private fun parsePart(token: String): SearchPart {
            val (minus, typedName, typedValue) = qualifierPattern.matchEntire(token)?.destructured ?: return SearchPart.Text(token)
            val name = typedName.lowercase()
            val value = typedValue.withoutQuotes()
            if (name !in knownQualifiers || value.isEmpty()) return SearchPart.Text(token)
            return SearchPart.Qualifier(name, value, excluded = minus.isNotEmpty())
        }

        private fun String.withoutQuotes(): String {
            val inner = removePrefix("\"").removeSuffix("\"")
            return if ('"' in inner) this else inner
        }

        private fun splitOutsideQuotes(text: String): List<String> {
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var quoted = false
            for (char in text) {
                if (char == '"') quoted = !quoted
                if (char.isWhitespace() && !quoted) {
                    if (current.isNotEmpty()) tokens += current.toString()
                    current.clear()
                } else {
                    current.append(char)
                }
            }
            if (current.isNotEmpty()) tokens += current.toString()
            return tokens
        }
    }
}
