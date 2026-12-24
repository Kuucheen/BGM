package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Tag
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

/** JSON including comments and unquoted keys, which many configuration files use. */
internal val JsonGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            val char = peek()
            when {
                char == '"' || char == '\'' -> {
                    val close = quoteEnd()
                    takeTo(close, if (isKeyEnd(close)) Tag else TokenType.String)
                }
                startsWith("//") -> takeTo(lineEnd(), TokenType.Comment)
                startsWith("/*") -> takeTo(indexOf("*/") + 2, TokenType.Comment)
                char.isDigit() || char == '-' -> readWhile(Constant) { it.isLetterOrDigit() || it in "+-." }
                char.isLetter() -> {
                    val from = pos
                    skipWhile { it.isLetterOrDigit() || it == '_' || it == '$' }
                    tokens.add(from, pos, if (isKeyEnd(pos)) Tag else Constant)
                }
                else -> pos++
            }
        }
    }
}

private fun Scanner.isKeyEnd(from: Int): Boolean {
    var index = from
    while (index < end && text[index].isWhitespace()) index++
    return charAt(index) == ':'
}

/** The position behind the string that starts here. It ends with the line at the latest. */
private fun Scanner.quoteEnd(escape: Char? = '\\', multiline: Boolean = false): Int {
    val quote = peek()
    var index = pos + 1
    while (index < end) {
        when (text[index]) {
            escape -> index++
            quote -> return index + 1
            '\n' -> if (!multiline) return index
        }
        index++
    }
    return end
}

private inline fun Scanner.readWhile(type: TokenType?, condition: (Char) -> Boolean) {
    val from = pos
    skipWhile(condition)
    if (type != null) tokens.add(from, pos, type)
}

internal val YamlGrammar = Grammar { YamlReader(it).read() }

private class YamlReader(private val scanner: Scanner) {
    fun read() = with(scanner) {
        while (!isAtEnd) {
            readLine()
            if (peek() == '\n') pos++
        }
    }

    private fun Scanner.readLine() {
        val lineStart = pos
        if (startsWith("---") || startsWith("...")) take(3, Entity)
        if (peek() == '%') return takeTo(lineEnd(), Keyword)
        pos = skipBlanks()
        var indent = -1
        while (peek() == '-' && (peek(1).isWhitespace() || pos + 1 == end)) {
            indent = pos - lineStart
            pos = skipBlanks(pos + 1)
        }
        val keyEnd = keyEnd()
        if (keyEnd > pos) {
            indent = pos - lineStart
            takeTo(keyEnd, Tag)
            pos = skipBlanks() + 1
        }
        readValue(indent)
    }

    /** The end of the key at the start of a line, or the current position if there is none. */
    private fun Scanner.keyEnd(): Int {
        if (peek() == '"' || peek() == '\'') {
            val close = quoteEnd()
            return if (charAt(skipBlanks(close)) == ':') close else pos
        }
        if (peek() in "#[{|&*!") return pos
        var index = pos
        while (index < end && text[index] != '\n') {
            if (text[index] == ':' && (index + 1 == end || text[index + 1].isWhitespace())) return index
            if (text[index] == '#' && text[index - 1].isWhitespace()) break
            index++
        }
        return pos
    }

    /** Reads the rest of the line, and the lines behind it that belong to the same text. */
    private fun Scanner.readValue(indent: Int) {
        while (!isAtEnd && peek() != '\n') {
            when (peek()) {
                ' ', '\t', '\r' -> pos++
                '#' -> takeTo(lineEnd(), TokenType.Comment)
                '"' -> takeTo(quoteEnd(multiline = true), TokenType.String)
                '\'' -> takeTo(quoteEnd(escape = null, multiline = true), TokenType.String)
                '&' -> readWhile(Entity) { !it.isWhitespace() }
                '*' -> readWhile(Variable) { !it.isWhitespace() }
                '!' -> readWhile(Keyword) { !it.isWhitespace() }
                '[', '{' -> readFlow()
                '|', '>' -> return readBlock(indent)
                else -> readPlain(plainEnd(""))
            }
        }
    }

    /** The end of text without quotes, which stops in front of comments and [stop] characters. */
    private fun Scanner.plainEnd(stop: String): Int {
        var index = pos + 1
        while (index < end) {
            val char = text[index]
            if (char == '\n' || char in stop || char == '#' && text[index - 1].isWhitespace()) break
            if (stop.isNotEmpty() && char == ':' && charAt(index + 1).isWhitespace()) break
            index++
        }
        while (text[index - 1].isWhitespace() && index - 1 > pos) index--
        return index
    }

    private fun Scanner.readPlain(target: Int) {
        val value = if (target - pos <= MAX_CONSTANT_LENGTH) text.substring(pos, target) else ""
        takeTo(target, if (value in constants || number.matches(value)) Constant else TokenType.String)
    }

    /** `[a, b]` and `{ a: b }`, which may span several lines. */
    private fun Scanner.readFlow() {
        var depth = 0
        do {
            when (peek()) {
                '[', '{' -> {
                    depth++
                    pos++
                }
                ']', '}' -> {
                    depth--
                    pos++
                }
                ',', ':', ' ', '\t', '\r', '\n' -> pos++
                '#' -> takeTo(lineEnd(), TokenType.Comment)
                '"', '\'' -> {
                    val close = quoteEnd()
                    takeTo(close, if (isKeyEnd(close)) Tag else TokenType.String)
                }
                '*' -> readWhile(Variable) { !it.isWhitespace() && it !in ",]}" }
                else -> {
                    val target = plainEnd(",[]{}")
                    if (charAt(target) == ':') takeTo(target, Tag) else readPlain(target)
                }
            }
        } while (depth > 0 && !isAtEnd)
    }

    /** Text behind `|` or `>`: all lines that are indented further than [indent]. */
    private fun Scanner.readBlock(indent: Int) {
        readWhile(Keyword) { it in "|>+-" || it.isDigit() }
        pos = skipBlanks()
        if (peek() == '#') takeTo(lineEnd(), TokenType.Comment)
        var bodyEnd = lineEnd()
        while (bodyEnd < end) {
            val content = skipBlanks(bodyEnd + 1)
            val isEmpty = charAt(content) == '\n' || charAt(content) == '\r'
            if (!isEmpty && content - bodyEnd - 1 <= indent) break
            bodyEnd = lineEnd(bodyEnd + 1)
        }
        takeTo(bodyEnd, TokenType.String)
    }

    private companion object {
        const val MAX_CONSTANT_LENGTH = 40
        val constants = setOf("true", "false", "null", "~", "yes", "no", "on", "off", "True", "False", "TRUE", "FALSE", "Null", "NULL")
        val number = Regex("""[-+]?(\d[\d_]*(\.\d+)?([eE][-+]?\d+)?|\.\d+|0x[\da-fA-F]+|0o[0-7]+|\.inf|\.nan)|\d{4}-\d\d-\d\d.*""")
    }
}

internal val TomlGrammar = codeGrammar {
    lineComment("#")
    strings("\"\"\"", multiline = true)
    strings("'''", multiline = true, escape = null)
    strings("\"")
    strings("'", escape = null)
    constantWords("true false inf nan")
    innerNameChars = "-"
    custom = { readTomlTable() || readTomlNumber() }
}

/** `[section]` and `[[section]]`, but not the lines of nested arrays. */
private fun CodeLexer.readTomlTable(): Boolean = with(scanner) {
    if (peek() != '[' || pos > start && charAt(pos - 1) != '\n') return false
    val line = text.substring(pos, lineEnd()).substringBefore('#').trimEnd()
    if (!line.endsWith(']') || ',' in line) return false
    val brackets = if (peek(1) == '[') 2 else 1
    pos += brackets
    take(line.length - 2 * brackets, Entity)
    pos += brackets
    true
}

/** Numbers, dates and times. */
private fun CodeLexer.readTomlNumber(): Boolean = with(scanner) {
    val digit = if (peek() == '-' || peek() == '+') peek(1) else peek()
    if (!digit.isDigit() || !charAt(pos - 1).let { it.isWhitespace() || it in "=[,\u0000" }) return false
    var index = pos + 1
    while (charAt(index).isLetterOrDigit() || charAt(index) in "_+-.:") index++
    takeTo(index, if (charAt(skipBlanks(index)) == '=') null else Constant)
    true
}

/** `.ini`, `.properties`, `.editorconfig` and similar files: one `key = value` per line. */
private class PropertiesGrammar(private val comments: String, private val separators: String, private val quotes: Boolean) : Grammar {
    override fun tokenize(scanner: Scanner) = with(scanner) {
        while (!isAtEnd) {
            pos = skipBlanks()
            val lineEnd = lineEnd()
            when {
                peek() in comments -> takeTo(lineEnd, TokenType.Comment)
                peek() == '[' -> {
                    pos++
                    takeTo(indexOf(']').coerceAtMost(lineEnd), Entity)
                }
                else -> readPair(lineEnd)
            }
            pos = lineEnd(pos) + 1
        }
    }

    private fun Scanner.readPair(lineEnd: Int) {
        val from = pos
        while (pos < lineEnd && text[pos] !in separators) pos += if (text[pos] == '\\') 2 else 1
        pos = pos.coerceAtMost(lineEnd)
        if (pos == lineEnd) return
        var keyEnd = pos
        while (keyEnd > from && text[keyEnd - 1].isWhitespace()) keyEnd--
        tokens.add(from, keyEnd, Keyword)
        while (pos < lineEnd) {
            val char = text[pos]
            when {
                quotes && char == '"' -> takeTo(quoteEnd(), TokenType.String)
                quotes && char in comments && text[pos - 1].isWhitespace() -> takeTo(lineEnd, TokenType.Comment)
                else -> pos++
            }
        }
    }
}

internal val IniGrammar: Grammar = PropertiesGrammar(comments = ";#", separators = "=", quotes = true)
internal val JavaPropertiesGrammar: Grammar = PropertiesGrammar(comments = "#!", separators = "=:", quotes = false)

/** `.gitignore`, `CODEOWNERS` and similar lists of file patterns. */
internal val PatternListGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            val char = peek()
            when {
                char == '#' && isFirstInLine() -> takeTo(lineEnd(), TokenType.Comment)
                char == '!' && isFirstInLine() || char == '*' || char == '?' -> take(1, Keyword)
                char == '@' && charAt(pos - 1).isWhitespace() -> readWhile(Entity) { !it.isWhitespace() }
                char == '\\' -> pos = (pos + 2).coerceAtMost(end)
                else -> pos++
            }
        }
    }
}

internal val GraphQlGrammar = codeGrammar {
    lineComment("#")
    strings("\"\"\"", multiline = true)
    strings("\"")
    keywords(
        "type input enum interface union scalar directive schema extend implements query mutation subscription fragment on repeatable",
    )
    constantWords("true false null String Int Float Boolean ID")
    declares("type input enum interface union scalar fragment query mutation subscription", Entity)
    annotations("@", Entity)
    variables("$", Variable)
    operators("=!|&", Keyword)
    constants = Constant
    custom = { readPlainField() }
}

/** Fields may be called `type` or `query`. */
private fun CodeLexer.readPlainField(): Boolean = with(scanner) {
    val nameEnd = nameEnd()
    if (nameEnd == pos || lastWord in graphQlDeclarations || charAt(nameEnd) !in ":(") return false
    takeTo(nameEnd, null)
    true
}

private val graphQlDeclarations = setOf("query", "mutation", "subscription")

internal val ProtobufGrammar = codeGrammar {
    cComments()
    strings("\"", "'")
    keywords(
        """edition enum export extend extensions group import local map message oneof option optional package public repeated required
        reserved returns rpc service stream syntax to weak
        bool bytes double fixed32 fixed64 float int32 int64 sfixed32 sfixed64 sint32 sint64 string uint32 uint64""",
    )
    constantWords("true false max inf nan")
    declares("message enum service rpc", Entity)
    declaresPath("package", Entity)
    operators("=", Keyword)
    constants = Constant
}

internal val HclGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}')
    cComments()
    lineComment("#")
    strings("\"", interpolation = interpolation)
    heredocs("<<", interpolation)
    keywords("for in if else endif endfor")
    constantWords("true false null")
    operators("+-*/%=<>!&|?", Keyword)
    innerNameChars = "-"
    calls = Entity
    custom = { readHclBlock() }
}

/** `resource "aws_instance" "name" {` */
private fun CodeLexer.readHclBlock(): Boolean = with(scanner) {
    if (!isFirstInLine()) return false
    val nameEnd = nameEnd()
    val next = charAt(skipBlanks(nameEnd))
    if (nameEnd == pos || next != '{' && next != '"') return false
    takeTo(nameEnd, Entity)
    true
}

internal val SqlGrammar = codeGrammar {
    ignoreCase = true
    lineComment("--")
    blockComment("/*", "*/")
    strings("'", multiline = true, escape = null, doubled = true)
    strings("\"", "`", escape = null)
    keywords(
        """add after all alter analyze and any as asc authorization auto_increment autoincrement before begin between both by call
        cascade case cast check cluster collate column commit concurrently constraint create cross cube current cursor database declare
        default deferrable deferred delete desc distinct do drop each else elsif end escape except exclude execute exists explain extension
        false fetch filter first following for foreign from full function generated grant group grouping having if ignore ilike immediate in
        index initially inner insert instead intersect interval into is isnull join key language last lateral leading left like limit
        lock loop match materialized merge minus natural next no not notnull null nulls of offset on only or order outer over overlaps
        partition policy preceding primary procedure range recursive references refresh reindex release rename replace restrict return
        returning returns revoke right role rollback rollup row rows savepoint schema select sequence session set similar some start table
        tablespace temp temporary then to trailing transaction trigger truncate union unique unlogged update use user using vacuum values
        view when where while window with within without
        bigint bigserial binary bit blob boolean bool bytea char character cidr clob date datetime decimal double enum float inet int
        integer json jsonb long mediumint mediumtext money nchar number numeric nvarchar precision real serial smallint text time timestamp
        timestamptz tinyint uuid varbinary varchar varying xml year zone""",
    )
    constantWords("true")
    declares("table view function procedure trigger index database schema", Entity)
    operators("+-*/%=<>!|", Keyword)
    calls = Constant
}
