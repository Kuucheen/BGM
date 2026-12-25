package io.github.kuucheen.bettergithub.core.code.syntax

/** Finds the tokens of a language in the text of a [Scanner], from its position to its end. */
internal fun interface Grammar {
    fun tokenize(scanner: Scanner)
}

/** Reads [text] from [pos] to [end] and collects [tokens]. */
internal class Scanner(val text: String, var pos: Int, val end: Int, val tokens: TokenList) {
    val start = pos
    val isAtEnd get() = pos >= end

    /** The character at a distance from the position, or `\u0000` outside of the text. */
    fun peek(distance: Int = 0): Char = charAt(pos + distance)

    fun charAt(index: Int): Char = if (index in start until end) text[index] else '\u0000'

    fun startsWith(prefix: String, at: Int = pos, ignoreCase: Boolean = false): Boolean =
        at + prefix.length <= end && text.startsWith(prefix, at, ignoreCase)

    /** The position of [string], or [limit]. It isn't searched any further, which would take long for every line of a file. */
    fun indexOf(string: String, from: Int = pos, limit: Int = end): Int {
        var index = indexOf(string[0], from, limit)
        while (index < limit && !startsWith(string, index)) index = indexOf(string[0], index + 1, limit)
        return index
    }

    fun indexOf(char: Char, from: Int = pos, limit: Int = end): Int {
        var index = from
        while (index < limit && text[index] != char) index++
        return index.coerceAtMost(limit)
    }

    /** The end of the line, or a place before that which is far enough away to look for the other end of something short. */
    fun nearLineEnd(): Int = indexOf('\n', pos, (pos + MAX_DISTANCE).coerceAtMost(end))

    fun lineEnd(from: Int = pos): Int = indexOf('\n', from)

    inline fun skipWhile(condition: (Char) -> Boolean) {
        while (pos < end && condition(text[pos])) pos++
    }

    /** The first position from [from] on that isn't a space or tab. */
    fun skipBlanks(from: Int = pos): Int {
        var index = from
        while (index < end && (text[index] == ' ' || text[index] == '\t')) index++
        return index
    }

    /** True if there are only blanks between the start of the line and [index]. */
    fun isFirstInLine(index: Int = pos): Boolean {
        var before = index - 1
        while (before >= start && (text[before] == ' ' || text[before] == '\t')) before--
        return before < start || text[before] == '\n'
    }

    /** Moves by [length] characters and gives them a color. */
    fun take(length: Int, type: TokenType?) = takeTo(pos + length, type)

    /** Moves to [target] and gives everything on the way a color. */
    fun takeTo(target: Int, type: TokenType?) {
        val limit = target.coerceAtMost(end)
        if (type != null) tokens.add(pos, limit, type)
        pos = limit
    }

    /** Lets another language handle the text up to [target]. */
    fun embed(grammar: Grammar, target: Int) {
        grammar.tokenize(Scanner(text, pos, target.coerceAtMost(end), tokens))
        pos = target.coerceAtMost(end)
    }

    private companion object {
        /** Minified files have lines of any length, which can't be searched completely again for every character. */
        const val MAX_DISTANCE = 1_000
    }
}
