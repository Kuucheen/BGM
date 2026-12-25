package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Tag
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

internal val DiffGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            val type = when (peek()) {
                '+' -> TokenType.Inserted
                '-' -> TokenType.Deleted
                '@' -> TokenType.DiffRange
                ' ', '\n' -> null
                else -> if (startsWith("diff ") || startsWith("index ")) Constant else null
            }
            takeTo(lineEnd(), type)
            pos++
        }
    }
}

internal val MarkdownGrammar = Grammar { MarkdownReader(it).read() }

private class MarkdownReader(private val scanner: Scanner) {
    fun read() = with(scanner) {
        if (startsWith("---\n")) readFrontMatter()
        while (!isAtEnd) {
            readLine()
            pos++
        }
    }

    private fun Scanner.readFrontMatter() {
        val close = indexOf("\n---", pos + 3)
        if (close == end) return
        embed(YamlGrammar, close + 1)
        take(3, Entity)
    }

    private fun Scanner.readLine() {
        pos = skipBlanks()
        while (peek() == '>') {
            take(1, Tag)
            pos = skipBlanks()
        }
        val lineEnd = lineEnd()
        val headingLevel = countOf('#')
        when {
            startsWith("```") || startsWith("~~~") -> return readFence()
            headingLevel in 1..6 && (charAt(pos + headingLevel).isWhitespace() || pos + headingLevel == end) ->
                return takeTo(lineEnd, TokenType.Heading)
            peek() in "-*_" && isRule(lineEnd) -> return takeTo(lineEnd, TokenType.Heading)
            peek() in "-*+" && peek(1) == ' ' -> take(1, TokenType.ListMarker)
            peek().isDigit() -> {
                var index = pos
                while (charAt(index).isDigit()) index++
                if (charAt(index) in ".)" && charAt(index + 1) == ' ') takeTo(index + 1, TokenType.ListMarker)
            }
        }
        readInline(lineEnd)
    }

    private fun Scanner.countOf(char: Char): Int {
        var count = 0
        while (peek(count) == char) count++
        return count
    }

    /** `---`, `* * *` */
    private fun Scanner.isRule(lineEnd: Int): Boolean {
        val mark = peek()
        val marks = (pos until lineEnd).count { text[it] == mark }
        return marks >= 3 && (pos until lineEnd).all { text[it] == mark || text[it].isWhitespace() }
    }

    /** A block of code in another language. */
    private fun Scanner.readFence() {
        val mark = peek()
        val fence = mark.toString().repeat(countOf(mark))
        val lineEnd = lineEnd()
        val language = text.substring(pos + fence.length, lineEnd).trim().takeWhile { !it.isWhitespace() && it !in ",{" }
        takeTo(lineEnd, TokenType.String)
        var close = lineEnd
        while (close < end && !startsWith(fence, skipBlanks(close + 1))) close = lineEnd(close + 1)
        val grammar = Languages.byName(language)?.grammar
        if (grammar != null) embed(grammar, close) else takeTo(close, Constant)
        if (isAtEnd) return
        pos++
        takeTo(lineEnd(), TokenType.String)
    }

    private fun Scanner.readInline(lineEnd: Int) {
        while (pos < lineEnd) {
            when (peek()) {
                '\\' -> pos = (pos + 2).coerceAtMost(lineEnd)
                '`' -> readCode(nearLineEnd())
                '*', '_' -> readEmphasis(nearLineEnd())
                '[' -> readLink(nearLineEnd(), lineEnd)
                '<' -> readHtml(nearLineEnd())
                else -> pos++
            }
        }
    }

    private fun Scanner.readCode(limit: Int) {
        val mark = "`".repeat(countOf('`'))
        val close = indexOf(mark, pos + mark.length, limit)
        if (close < limit) takeTo(close + mark.length, Constant) else pos += mark.length
    }

    private fun Scanner.readEmphasis(limit: Int) {
        val count = countOf(peek()).coerceAtMost(3)
        val mark = peek().toString().repeat(count)
        val close = indexOf(mark, pos + count, limit)
        val isInWord = peek() == '_' && charAt(pos - 1).isLetterOrDigit()
        if (close >= limit || isInWord || peek(count).isWhitespace() || charAt(close - 1).isWhitespace()) {
            pos += count
        } else {
            takeTo(close + count, if (count == 1) TokenType.Italic else TokenType.Bold)
        }
    }

    /** `[text](address)` and `[text]: address` */
    private fun Scanner.readLink(limit: Int, lineEnd: Int) {
        val close = indexOf(']', limit = limit)
        pos++
        if (close >= limit || charAt(close + 1) !in "(:[") return
        takeTo(close, TokenType.String)
        pos += 2
        when (text[close + 1]) {
            '(' -> takeTo(indexOf(')', limit = lineEnd), TokenType.Link)
            ':' -> {
                pos = skipBlanks()
                takeTo(lineEnd, TokenType.Link)
            }
        }
    }

    private fun Scanner.readHtml(limit: Int) {
        if (startsWith("<!--")) return embed(HtmlTagGrammar, indexOf("-->") + 3)
        // Tags may go on in the next lines, but not for long.
        val close = indexOf('>', limit = (pos + MAX_TAG_LENGTH).coerceAtMost(end)) + 1
        val isTag = peek(1).isLetter() || peek(1) == '/' || peek(1) == '!'
        val isAddress = startsWith("<http")
        when {
            !isTag || charAt(close - 1) != '>' -> pos++
            isAddress -> {
                pos++
                takeTo((close - 1).coerceAtMost(limit), TokenType.Link)
            }
            else -> embed(HtmlTagGrammar, close)
        }
    }

    private companion object {
        const val MAX_TAG_LENGTH = 1_000
        val HtmlTagGrammar: Grammar = MarkupGrammar(attributes = Constant, coloredQuotes = false, embedsLanguages = false)
    }
}

internal val LatexGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            when (peek()) {
                '%' -> takeTo(lineEnd(), TokenType.Comment)
                '\\' -> readLatexCommand()
                '$' -> {
                    val mark = if (peek(1) == '$') "$$" else "$"
                    takeTo(indexOf(mark, pos + mark.length) + mark.length, TokenType.String)
                }
                '&' -> take(1, Keyword)
                else -> pos++
            }
        }
    }
}

private fun Scanner.readLatexCommand() {
    val from = pos++
    if (!peek().isLetter() && peek() != '@') {
        pos = (pos + 1).coerceAtMost(end)
        return
    }
    skipWhile { it.isLetter() || it == '@' }
    if (peek() == '*') pos++
    val name = text.substring(from + 1, pos).removeSuffix("*")
    tokens.add(from, pos, if (name in latexKeywords) Keyword else Constant)
    val argumentType = when (name) {
        "begin", "end", "newcommand", "renewcommand", "newenvironment", "label", "ref", "cite", "eqref", "autoref" -> Entity
        "part", "chapter", "section", "subsection", "subsubsection", "paragraph", "title" -> TokenType.Heading
        "documentclass", "usepackage", "input", "include", "bibliography", "url", "href" -> TokenType.String
        "textbf" -> TokenType.Bold
        "textit", "emph" -> TokenType.Italic
        else -> return
    }
    if (peek() == '[') {
        pos++
        takeTo(indexOf(']', limit = lineEnd()), Variable)
        if (peek() == ']') pos++
    }
    if (peek() != '{') return
    pos++
    takeTo(indexOf('}', limit = lineEnd()), argumentType)
}

private val latexKeywords = setOf(
    "documentclass", "usepackage", "begin", "end", "input", "include", "newcommand", "renewcommand", "newenvironment", "def", "let",
    "part", "chapter", "section", "subsection", "subsubsection", "paragraph", "if", "else", "fi",
)
