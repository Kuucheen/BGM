package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Tag
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

/** CSS, and its dialects with nested rules and variables. */
private class StyleSheetGrammar(private val dialect: Dialect) : Grammar {
    enum class Dialect { Css, Scss, Less }

    private val isCss = dialect == Dialect.Css

    override fun tokenize(scanner: Scanner) = with(scanner) {
        while (!isAtEnd) {
            val char = peek()
            when {
                char.isWhitespace() || char in "{};," -> pos++
                startsWith("/*") -> takeTo(indexOf("*/") + 2, TokenType.Comment)
                !isCss && startsWith("//") -> takeTo(lineEnd(), TokenType.Comment)
                char == '@' && !isLessVariable() -> readAtRule()
                isDeclaration() -> readDeclaration()
                else -> readSelector()
            }
        }
    }

    private fun Scanner.isLessVariable() = dialect == Dialect.Less && charAt(skipBlanks(nameEnd(pos + 1))) in ":("

    private fun Scanner.nameEnd(from: Int): Int {
        var index = from
        while (charAt(index).let { it.isLetterOrDigit() || it == '-' || it == '_' }) index++
        return index
    }

    private fun Scanner.stringEnd(quote: Char): Int {
        var index = pos + 1
        while (index < end && text[index] != quote && text[index] != '\n') index++
        return index + 1
    }

    /** Tells `color: red;` from `a:hover {`. */
    private fun Scanner.isDeclaration(): Boolean {
        val prefix = if (peek() == '$' || peek() == '@') 1 else 0
        val nameEnd = nameEnd(pos + prefix)
        if (nameEnd == pos + prefix || charAt(skipBlanks(nameEnd)) != ':') return false
        if (prefix == 1 || startsWith("--")) return true
        var index = nameEnd + 1
        while (index < end) {
            when (text[index]) {
                ';', '}' -> return true
                '{' -> if (text[index - 1] != '#') return false else index = indexOf('}', index)
                '\n' -> if (isCss && charAt(index - 1) != ',' && charAt(index - 1) != ':') return true
            }
            index++
        }
        return true
    }

    private fun Scanner.readDeclaration() {
        val from = pos
        if (peek() == '$' || peek() == '@') pos++
        pos = nameEnd(pos)
        when (text[from]) {
            '$' -> tokens.add(from, pos, Variable)
            '@' -> Unit
            else -> tokens.add(from, pos, Constant)
        }
        pos = skipBlanks() + 1
        readValue(";}")
    }

    private fun Scanner.readAtRule() {
        val from = pos++
        pos = nameEnd(pos)
        tokens.add(from, pos, Keyword)
        when (text.substring(from, pos)) {
            "@mixin", "@include", "@function" -> {
                pos = skipBlanks()
                val name = pos
                pos = nameEnd(pos)
                tokens.add(name, pos, Entity)
            }
            "@extend" -> return readSelector()
        }
        readValue(";{")
    }

    /** Reads up to one of the characters in [stop], outside of parentheses. */
    private fun Scanner.readValue(stop: String) {
        var depth = 0
        while (!isAtEnd) {
            val char = peek()
            when {
                char in stop && depth == 0 -> return
                char == '(' -> {
                    depth++
                    pos++
                }
                char == ')' -> {
                    depth--
                    pos++
                }
                startsWith("/*") -> takeTo(indexOf("*/") + 2, TokenType.Comment)
                !isCss && startsWith("//") -> takeTo(lineEnd(), TokenType.Comment)
                char == '"' || char == '\'' -> takeTo(stringEnd(char), TokenType.String)
                startsWith("#{") -> takeTo(indexOf('}') + 1, Variable)
                char == '#' -> takeTo(nameEnd(pos + 1), if (isCss) TokenType.String else Constant)
                char == '$' -> takeTo(nameEnd(pos + 1), Variable)
                char == '!' -> takeTo(nameEnd(pos + 1), Keyword)
                char.isDigit() || char in ".-+" && (peek(1).isDigit() || peek(1) == '.' && peek(2).isDigit()) -> readNumber()
                char.isLetter() || char == '-' && peek(1).let { it.isLetter() || it == '-' } || char == '_' -> readWord()
                !isCss && char in "+*/=<>-" -> take(1, Keyword)
                else -> pos++
            }
        }
    }

    private fun Scanner.readNumber() {
        val from = pos++
        skipWhile { it.isDigit() || it == '.' }
        tokens.add(from, pos, Constant)
        if (isCss) skipWhile { it.isLetter() || it == '%' } else {
            val unit = pos
            skipWhile { it.isLetter() || it == '%' }
            tokens.add(unit, pos, Keyword)
        }
    }

    private fun Scanner.readWord() {
        val from = pos
        pos = nameEnd(pos)
        val word = text.substring(from, pos)
        val next = peek()
        when {
            word == "url" && next == '(' -> {
                tokens.add(from, pos, Entity)
                if (peek(1) !in "\"'") pos = indexOf(')')
            }
            next == '(' -> tokens.add(from, pos, if (isCss) Entity else Constant)
            next == ':' || word == "and" || word == "not" || word == "or" || word == "only" -> tokens.add(from, pos, Constant)
        }
    }

    private fun Scanner.readSelector() {
        while (!isAtEnd) {
            val char = peek()
            when {
                char == '{' || char == ';' || char == '}' -> return
                startsWith("/*") -> takeTo(indexOf("*/") + 2, TokenType.Comment)
                char == '.' || char == '#' || char == '%' -> readName(prefix = 1, if (isCss) Constant else Entity)
                char == ':' -> readName(prefix = if (peek(1) == ':') 2 else 1, if (isCss) Constant else Entity)
                char == '&' -> take(1, Tag)
                char == '[' -> readAttributeSelector()
                char.isLetter() || char == '*' -> takeTo(nameEnd(pos + 1), Tag)
                char.isDigit() -> {
                    val from = pos
                    skipWhile { it.isDigit() || it == '.' }
                    tokens.add(from, pos, Constant)
                }
                char in ">+~" -> take(1, if (isCss) Constant else null)
                else -> pos++
            }
        }
    }

    /** A class, id or pseudo class. Plain CSS leaves the character in front of it uncolored. */
    private fun Scanner.readName(prefix: Int, type: TokenType) {
        val nameEnd = nameEnd(pos + prefix)
        if (isCss) pos += prefix
        takeTo(nameEnd.coerceAtLeast(pos), type)
    }

    private fun Scanner.readAttributeSelector() {
        pos++
        val from = pos
        skipWhile { it !in "]\"'" }
        tokens.add(from, pos, Constant)
        if (peek() == '"' || peek() == '\'') takeTo(indexOf(peek(), pos + 1) + 1, TokenType.String)
    }
}

internal val CssGrammar: Grammar = StyleSheetGrammar(StyleSheetGrammar.Dialect.Css)
internal val ScssGrammar: Grammar = StyleSheetGrammar(StyleSheetGrammar.Dialect.Scss)
internal val LessGrammar: Grammar = StyleSheetGrammar(StyleSheetGrammar.Dialect.Less)
