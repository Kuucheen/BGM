package io.github.kuucheen.bettergithub.feature.search.explore

/** A page from the repository `github/explore`, which github.com's topics and collections are made from. */
data class ExploreDocument(val fields: Map<String, String>, val items: List<String>, val body: String) {
    val title: String? get() = fields["display_name"]

    /** [body] without the addresses of its links. */
    val plainText: String get() = body.replace(link, "$1").replace(Regex("""\s+"""), " ")

    /** The entries of a field such as `aliases: reactjs, react-js`. */
    fun list(name: String): List<String> = fields[name].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        private val link = Regex("""!?\[([^]]*)]\([^)]*\)""")
        private val field = Regex("""([a-z_]+):\s*(.*)""")

        /** Reads the metadata between the lines `---` and the Markdown text after them. */
        fun parse(text: String): ExploreDocument {
            val lines = text.replace("\r\n", "\n").trim().lines()
            val end = if (lines.first().trim() == "---") lines.drop(1).indexOfFirst { it.trim() == "---" } + 1 else 0
            if (end == 0) return ExploreDocument(emptyMap(), emptyList(), text.trim())

            val fields = linkedMapOf<String, String>()
            val items = mutableListOf<String>()
            var name: String? = null
            for (line in lines.subList(1, end)) {
                val match = field.matchEntire(line)
                when {
                    match != null -> {
                        name = match.groupValues[1]
                        fields[name] = match.groupValues[2].trim()
                    }
                    line.trimStart().startsWith("- ") ->
                        if (name == "items") items += line.trimStart().removePrefix("- ").trim().unquoted()
                    // Long values continue in the next line.
                    name != null -> fields[name] = "${fields[name]} ${line.trim()}".trim()
                }
            }
            return ExploreDocument(
                fields = fields.mapValues { it.value.unquoted() }.filterValues { it.isNotEmpty() },
                items = items,
                body = lines.drop(end + 1).joinToString("\n").trim(),
            )
        }

        private fun String.unquoted(): String {
            val quote = firstOrNull()
            return if (length > 1 && (quote == '"' || quote == '\'') && last() == quote) substring(1, lastIndex) else this
        }
    }
}
