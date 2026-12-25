package io.github.kuucheen.bettergithub.core.code.syntax

/** Something that starts with fixed characters, such as a comment or string. */
internal sealed class Rule(val open: String) {
    /** Reads the thing if it is one. The scanner stands at [open]. */
    abstract fun read(lexer: CodeLexer): Boolean
}

internal class LineRule(open: String, private val type: TokenType, private val onlyAfterSpace: Boolean) : Rule(open) {
    override fun read(lexer: CodeLexer): Boolean = with(lexer.scanner) {
        if (onlyAfterSpace && pos > start && !charAt(pos - 1).isWhitespace()) return false
        takeTo(lineEnd(), type)
        true
    }
}

internal class BlockRule(open: String, private val close: String, private val nested: Boolean, private val type: TokenType) : Rule(open) {
    override fun read(lexer: CodeLexer): Boolean = with(lexer.scanner) {
        val from = pos
        var depth = 1
        pos += open.length
        var closing = indexOf(close)
        var opening = if (nested) indexOf(open) else end
        while (depth > 0 && !isAtEnd) {
            if (closing < pos) closing = indexOf(close)
            if (opening < pos) opening = indexOf(open)
            if (opening < closing) {
                depth++
                pos = opening + open.length
            } else {
                depth--
                pos = (closing + close.length).coerceAtMost(end)
            }
        }
        tokens.add(from, pos, type)
        true
    }
}

internal class StringRule(
    open: String,
    private val close: String,
    private val multiline: Boolean,
    private val escape: Char?,
    /** Whether [close] is written twice to have it in the string. */
    private val doubled: Boolean,
    private val type: TokenType,
    private val interpolation: Interpolation?,
) : Rule(open) {
    override fun read(lexer: CodeLexer): Boolean {
        lexer.scanner.readTo(lexer, open.length)
        lexer.expressionExpected = false
        return true
    }

    private fun Scanner.readTo(lexer: CodeLexer, skip: Int) {
        var from = pos
        pos = (pos + skip).coerceAtMost(end)
        while (!isAtEnd) {
            val char = text[pos]
            when {
                char == '\n' && !multiline -> break
                interpolation != null && lexer.startsInterpolation(interpolation) -> {
                    tokens.add(from, pos, type)
                    lexer.readInterpolation(interpolation)
                    from = pos
                }
                char == escape -> pos = (pos + 2).coerceAtMost(end)
                char == close[0] && startsWith(close) -> {
                    pos += close.length
                    if (!doubled || !startsWith(close)) break
                    pos += close.length
                }
                else -> pos++
            }
        }
        tokens.add(from, pos, type)
    }
}

/** A name with a prefix, such as `@Foo` or `$foo`. */
internal class PrefixRule(open: String, private val type: TokenType?) : Rule(open) {
    override fun read(lexer: CodeLexer): Boolean = with(lexer.scanner) {
        val nameStart = pos + open.length
        if (!lexer.syntax.startsName(charAt(nameStart))) return false
        var index = nameStart
        while (index < end && lexer.syntax.continuesName(text[index])) index++
        takeTo(index, type)
        lexer.expressionExpected = false
        true
    }
}

/** Text between `<<EOF` and a line that says `EOF`. The rest of the first line is still code. */
internal class HeredocRule(open: String, private val interpolation: Interpolation?) : Rule(open) {
    override fun read(lexer: CodeLexer): Boolean = with(lexer.scanner) {
        var index = pos + open.length
        while (charAt(index) in "-~") index++
        index = skipBlanks(index)
        val quote = charAt(index).takeIf { it in "'\"`" }
        if (quote != null) index++
        val nameStart = index
        while (charAt(index).isLetterOrDigit() || charAt(index) == '_') index++
        if (index == nameStart || !lexer.canNest) return false
        val name = text.substring(nameStart, index)
        if (quote != null && charAt(index) == quote) index++
        takeTo(index, TokenType.Keyword)

        val body = lineEnd()
        lexer.runTo(body)
        val close = closingLine(name, body)
        if (interpolation == null || quote == '\'') takeTo(close, TokenType.String) else lexer.readText(close, interpolation)
        pos = skipBlanks()
        if (startsWith(name)) take(name.length, TokenType.Keyword)
        true
    }

    private fun Scanner.closingLine(name: String, from: Int): Int {
        var line = from
        while (line < end) {
            val content = skipBlanks(line + 1)
            if (startsWith(name, content) && !charAt(content + name.length).let { it.isLetterOrDigit() || it == '_' }) return line + 1
            line = lineEnd(line + 1)
        }
        return end
    }
}
