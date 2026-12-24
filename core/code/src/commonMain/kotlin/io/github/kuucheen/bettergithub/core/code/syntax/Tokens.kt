package io.github.kuucheen.bettergithub.core.code.syntax

/** The colors GitHub distinguishes in code. Everything that isn't part of a token has the default text color. */
internal enum class TokenType {
    Comment,

    /** Numbers, `true`, properties, and in many languages operators. */
    Constant,

    /** Names of functions and, depending on the language, of types. */
    Entity,

    /** Names of tags, keys of JSON and YAML. */
    Tag,
    Keyword,
    String,
    Regexp,
    Variable,
    Heading,
    Bold,
    Italic,
    ListMarker,
    Link,
    Inserted,
    Deleted,
    DiffRange,
}

/** Colored ranges of a text in ascending order, stored compactly because large files have hundreds of thousands. */
internal class TokenList {
    private var starts = IntArray(64)
    private var ends = IntArray(64)
    private var types = ByteArray(64)

    var size = 0
        private set

    fun start(index: Int) = starts[index]

    fun end(index: Int) = ends[index]

    fun type(index: Int): TokenType = TokenType.entries[types[index].toInt()]

    /** Adds a range behind all others. */
    fun add(start: Int, end: Int, type: TokenType) {
        if (end <= start) return
        val last = size - 1
        if (last >= 0 && ends[last] == start && types[last].toInt() == type.ordinal) {
            ends[last] = end
            return
        }
        if (size == starts.size) {
            starts = starts.copyOf(size * 2)
            ends = ends.copyOf(size * 2)
            types = types.copyOf(size * 2)
        }
        starts[size] = start
        ends[size] = end
        types[size] = type.ordinal.toByte()
        size++
    }

    /** The index of the first token that ends after [offset], or [size]. */
    fun firstEndingAfter(offset: Int): Int {
        var low = 0
        var high = size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (ends[middle] > offset) high = middle else low = middle + 1
        }
        return low
    }
}
