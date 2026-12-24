package io.github.kuucheen.bettergithub.feature.projects.filter

/** The parts of a filter such as `status:"In progress",Done -label:bug estimate:>=3 crash`. All of them have to match. */
internal sealed interface FilterTerm {
    val negated: Boolean

    data class Text(val text: String, override val negated: Boolean = false) : FilterTerm

    /** `name:a,b`, which matches when any of the [operands] does. */
    data class Qualifier(val name: String, val operands: List<Operand>, override val negated: Boolean = false) : FilterTerm
}

internal sealed interface Operand {
    data class Exact(val value: String) : Operand
    data class Compared(val comparison: Comparison, val value: String) : Operand

    /** `1..5`. A null end is open, written as `*`. */
    data class Range(val from: String?, val to: String?) : Operand
}

internal enum class Comparison(val symbol: String) { AtLeast(">="), AtMost("<="), More(">"), Less("<") }

internal fun parseFilter(filter: String): List<FilterTerm> = FilterParser(filter).parse()

private class FilterParser(private val source: String) {
    private var position = 0

    fun parse(): List<FilterTerm> = buildList {
        while (true) {
            skipSpaces()
            if (position >= source.length) return@buildList
            term()?.let(::add)
        }
    }

    /** Null for qualifiers without a value, which people have while they are still typing. */
    private fun term(): FilterTerm? {
        val negated = peek() == '-' && source.getOrNull(position + 1)?.isWhitespace() == false
        if (negated) position++
        val start = position
        val quoted = peek() == '"'
        val name = if (quoted) quotedText() else takeWhile { !it.isWhitespace() && it != ':' && it != '"' }
        if (peek() == ':' && name.isNotEmpty() && !source.startsWith("//", position + 1)) {
            position++
            val operands = operands()
            return if (operands.isEmpty()) null else FilterTerm.Qualifier(name.toFilterKey(), operands, negated)
        }
        if (quoted) return name.ifBlank { null }?.let { FilterTerm.Text(it, negated) }
        position = start
        val text = takeWhile { !it.isWhitespace() }.trim('"')
        return if (text.isEmpty()) null else FilterTerm.Text(text, negated)
    }

    private fun operands(): List<Operand> = buildList {
        while (position < source.length && !source[position].isWhitespace()) {
            if (peek() == ',') position++ else operand()?.let(::add)
        }
    }

    private fun operand(): Operand? {
        val comparison = Comparison.entries.firstOrNull { source.startsWith(it.symbol, position) }
        if (comparison != null) {
            position += comparison.symbol.length
            return word().ifEmpty { null }?.let { Operand.Compared(comparison, it) }
        }
        val from = word()
        if (!source.startsWith("..", position)) return from.ifEmpty { null }?.let(Operand::Exact)
        position += 2
        return Operand.Range(from.asBound(), word().asBound())
    }

    private fun String.asBound() = takeUnless { isEmpty() || this == "*" }

    /** A value up to the next space, comma or `..`, unless those are inside quotation marks. */
    private fun word(): String = buildString {
        while (position < source.length) {
            when {
                peek() == '"' -> append(quotedText())
                source[position].isWhitespace() || peek() == ',' || source.startsWith("..", position) -> return@buildString
                else -> append(source[position++])
            }
        }
    }

    private fun quotedText(): String {
        position++
        val text = takeWhile { it != '"' }
        position++
        return text
    }

    private inline fun takeWhile(accept: (Char) -> Boolean): String {
        val start = position
        while (position < source.length && accept(source[position])) position++
        return source.substring(start, position)
    }

    private fun skipSpaces() {
        takeWhile { it.isWhitespace() }
    }

    private fun peek(): Char? = source.getOrNull(position)

    private fun String.toFilterKey() = trim().lowercase().replace(Regex("\\s+"), "-")
}

/** [value] as it has to be written in a filter, with quotation marks if it needs them. */
internal fun quoteForFilter(value: String): String =
    if (value.isEmpty() || value.any { it.isWhitespace() || it in ",\":" } || ".." in value) "\"${value.replace("\"", "")}\"" else value
