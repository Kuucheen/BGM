package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Tag
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

private const val JS_KEYWORDS = """
    as async await break case catch class const continue debugger default delete do else export extends finally for from function get if
    import in instanceof let new of return set static switch throw try typeof var void while with yield
"""

private const val TS_KEYWORDS = """
    abstract accessor asserts declare enum implements infer interface is keyof module namespace out override private protected public
    readonly satisfies type unique
"""

private fun javaScript(typed: Boolean, jsx: Boolean) = codeGrammar {
    cComments()
    lineComment("#!")
    strings("\"", "'")
    strings("`", multiline = true, interpolation = Interpolation("\${", '}'))
    keywords(JS_KEYWORDS)
    if (typed) keywords(TS_KEYWORDS)
    constantWords("true false null undefined NaN Infinity")
    declares("class", if (typed) null else Variable)
    if (typed) {
        declares("interface type", null)
        declares("enum", Variable)
    }
    declaresFunctions("function", Entity)
    nameChars = "$"
    operators("+-*/%=<>!&|^~", Constant)
    calls = Entity
    constructorCalls = Variable
    members = Constant
    keys = Constant
    constants = Constant
    regexLiterals = true
    if (!typed) capitalized = Variable
    custom = {
        readPlainKeyword(typed) || readArrowFunctionName() || typed && (readUsedType() || readOptionalMember()) || jsx && readJsx()
    }
}

internal val JavaScriptGrammar = javaScript(typed = false, jsx = true)
internal val TypeScriptGrammar = javaScript(typed = true, jsx = false)
internal val TsxGrammar = javaScript(typed = true, jsx = true)

private val contextualKeywords = setOf(
    "as", "async", "from", "get", "of", "set", "static", "abstract", "accessor", "asserts", "declare", "infer", "is", "module", "namespace",
    "out", "override", "readonly", "satisfies", "type", "unique", "public", "private", "protected", "default", "class", "for", "in", "with",
    "delete", "do", "if", "import", "new", "return", "switch", "this", "enum", "interface",
)

/** Many keywords are also used as names: `{ type: 1 }`, `from(x)`, `const type = 1`. */
private fun CodeLexer.readPlainKeyword(typed: Boolean): Boolean = with(scanner) {
    if (!peek().isLowerCase()) return false
    val nameEnd = nameEnd()
    if (nameEnd - pos > 10) return false
    val word = text.substring(pos, nameEnd)
    if (word !in contextualKeywords) return false
    val nextIndex = skipBlanks(nameEnd)
    val next = charAt(nextIndex)
    val isKey = charAt(nameEnd) == ':' && word != "default" || typed && startsWith("?:", nameEnd)
    val isName = isKey || word in softWords && (next in ".,;)=+-*/<>&|?(:]}\n" || next == '\u0000') && !startsWith("...", nextIndex) &&
        !(word == "async" && next == '(' || word == "from" && next in "'\"")
    if (!isName) return false
    takeTo(nameEnd, if (isKey) Constant else if (next == '(') Entity else null)
    expressionExpected = false
    true
}

private val softWords = setOf(
    "as", "async", "from", "get", "of", "set", "abstract", "accessor", "asserts", "declare", "infer", "is", "module", "namespace", "out",
    "override", "readonly", "satisfies", "type", "unique",
)

/** `const foo = (a) => …` declares a function. */
private fun CodeLexer.readArrowFunctionName(): Boolean = with(scanner) {
    if (lastWord != "const" && lastWord != "let" || !startsWith("$lastWord ", pos - lastWord.length - 1)) return false
    val nameEnd = nameEnd()
    if (nameEnd == pos || !startsWith(" = ", nameEnd)) return false
    var value = nameEnd + 3
    if (startsWith("async ", value)) value += 6
    val parametersEnd = if (charAt(value) == '(') closingParenthesis(value) + 1 else wordEnd(value)
    val isFunction = startsWith("function", value) || startsWith(" => ", parametersEnd)
    if (!isFunction) return false
    takeTo(nameEnd, if (peek().isUpperCase()) Variable else Entity)
    expressionExpected = false
    true
}

private fun Scanner.wordEnd(from: Int): Int {
    var index = from
    while (charAt(index).isLetterOrDigit() || charAt(index) == '_') index++
    return index
}

/** The position of the parenthesis that closes the one at [open]. It isn't searched far. */
private fun Scanner.closingParenthesis(open: Int): Int {
    var depth = 0
    for (index in open until (open + 400).coerceAtMost(end)) {
        if (text[index] == '(') depth++
        if (text[index] == ')' && --depth == 0) {
            // A return type may stand between the parameters and the arrow.
            val arrow = indexOf(" => ", index)
            return if (charAt(index + 1) == ':' && arrow < lineEnd(index)) arrow - 1 else index
        }
    }
    return end
}

/** In TypeScript capitalized names are only colored where they are values: `Foo.bar`, `new Foo`, `import { Foo }`. */
private fun CodeLexer.readUsedType(): Boolean = with(scanner) {
    if (!peek().isUpperCase() || charAt(pos - 1) == '.') return false
    val nameEnd = nameEnd()
    val isValue = lastWord == "new" && startsWith("new ", pos - 4) || charAt(nameEnd) == '.' || isInImport()
    if (!isValue) return false
    val name = text.substring(pos, nameEnd)
    takeTo(nameEnd, if (name.length > 1 && name.all { it.isUpperCase() || it.isDigit() || it == '_' }) Constant else Variable)
    expressionExpected = false
    true
}

private fun CodeLexer.isInImport(): Boolean = with(scanner) {
    val lineStart = text.lastIndexOf('\n', pos - 1) + 1
    startsWith("import ", lineStart) || startsWith("export {", lineStart)
}

/** `foo?: number` */
private fun CodeLexer.readOptionalMember(): Boolean = with(scanner) {
    val nameEnd = nameEnd()
    if (nameEnd == pos || !startsWith("?:", nameEnd) || !isFirstInLine()) return false
    takeTo(nameEnd, Constant)
    expressionExpected = false
    true
}

private fun CodeLexer.readJsx(): Boolean = with(scanner) {
    if (peek() != '<' || !expressionExpected || !(peek(1).isLetter() || peek(1) == '>')) return false
    // `<T,>(x: T) => …` and `<T extends Foo>(…) => …` are generic functions.
    val nameEnd = wordEnd(pos + 1)
    if (charAt(nameEnd) == ',' || startsWith(" extends ", nameEnd)) return false
    readJsxElement()
    expressionExpected = false
    true
}

/** Reads an element with everything in it. The scanner stands at its `<`. */
private fun CodeLexer.readJsxElement() = with(scanner) {
    var depth = 0
    while (!isAtEnd) {
        when {
            startsWith("</") -> {
                pos += 2
                readJsxName()
                pos = indexOf('>')
                take(1, Constant)
                depth--
            }
            peek() == '<' -> {
                take(1, Constant)
                readJsxName()
                if (!readJsxAttributes()) depth++
            }
            peek() == '{' -> {
                pos++
                expressionExpected = true
                run(closing = '}')
                pos = (pos + 1).coerceAtMost(end)
            }
            else -> pos++
        }
        if (depth == 0) break
    }
}

private fun CodeLexer.readJsxName() = with(scanner) {
    var isFirst = true
    while (true) {
        val from = pos
        skipWhile { it.isLetterOrDigit() || it in "_-:" }
        if (pos > from) {
            if (!isFirst) tokens.add(from, pos, Constant) else if (text[from].isUpperCase()) tokens.add(from, pos, Variable)
        }
        isFirst = false
        if (peek() != '.') break
        pos++
    }
}

/** Reads up to the end of the tag. Returns true if it ends with `/>`. */
private fun CodeLexer.readJsxAttributes(): Boolean = with(scanner) {
    while (!isAtEnd) {
        val char = peek()
        when {
            startsWith("/>") -> {
                pos += 2
                return true
            }
            char == '>' -> {
                take(1, Constant)
                return false
            }
            char == '{' -> {
                pos++
                expressionExpected = true
                run(closing = '}')
                pos = (pos + 1).coerceAtMost(end)
            }
            char == '"' || char == '\'' -> takeTo(indexOf(char, pos + 1) + 1, TokenType.String)
            char == '=' -> take(1, Constant)
            char.isLetter() -> {
                val from = pos
                skipWhile { it.isLetterOrDigit() || it in "_-:." }
                tokens.add(from, pos, Constant)
            }
            startsWith("/*") -> takeTo(indexOf("*/") + 2, TokenType.Comment)
            else -> pos++
        }
    }
    false
}

/** HTML and everything that looks like it. */
internal class MarkupGrammar(
    private val attributes: TokenType = Entity,
    private val entities: TokenType? = null,
    /** Whether the quotes around values have the color of strings, too. */
    private val coloredQuotes: Boolean = true,
    /** Whether `<script>` and `<style>` contain other languages. */
    private val embedsLanguages: Boolean = true,
    /** Reads parts that aren't HTML, such as `{{ foo }}` or `{#if}`. */
    private val readTemplate: Scanner.() -> Boolean = { false },
) : Grammar {
    override fun tokenize(scanner: Scanner) = with(scanner) {
        while (!isAtEnd) {
            when {
                startsWith("<!--") -> takeTo(indexOf("-->") + 3, TokenType.Comment)
                startsWith("<![CDATA[") -> takeTo(indexOf("]]>") + 3, TokenType.String)
                startsWith("<!") -> takeTo(indexOf('>') + 1, Constant)
                peek() == '<' && (peek(1).isLetter() || peek(1) == '?' || peek(1) == '/') -> readTag()
                peek() == '&' -> readEntity()
                readTemplate() -> Unit
                else -> pos++
            }
        }
    }

    private fun Scanner.readTag() {
        val isClosing = peek(1) == '/'
        pos += if (isClosing || peek(1) == '?') 2 else 1
        val from = pos
        skipWhile { it.isLetterOrDigit() || it in "_-:." }
        tokens.add(from, pos, Tag)
        val name = text.substring(from, pos).lowercase()
        val attributesStart = pos
        val isEmpty = readAttributes()
        if (embedsLanguages && !isClosing && !isEmpty && (name == "script" || name == "style")) {
            val language = languageOf(name, text.substring(attributesStart, pos))
            val close = indexOfIgnoringCase("</$name", pos)
            if (language != null) embed(language, close) else pos = close
        }
    }

    private fun Scanner.indexOfIgnoringCase(string: String, from: Int): Int =
        text.indexOf(string, from, ignoreCase = true).let { if (it < 0 || it > end) end else it }

    private fun languageOf(tag: String, attributes: String): Grammar? {
        val language = Regex("""lang=["']?(\w+)""").find(attributes)?.groupValues?.get(1)
        if (language != null) return Languages.byName(language)?.grammar
        if (tag == "style") return CssGrammar
        val type = Regex("""type=["']([^"']+)""").find(attributes)?.groupValues?.get(1)
        return when {
            type == null || "javascript" in type || type == "module" -> JavaScriptGrammar
            "json" in type || type == "importmap" -> JsonGrammar
            else -> null
        }
    }

    /** Reads up to the end of the tag. Returns true if it ends with `/>`. */
    private fun Scanner.readAttributes(): Boolean {
        while (!isAtEnd) {
            val char = peek()
            when {
                char == '>' -> {
                    pos++
                    return charAt(pos - 2) == '/' || charAt(pos - 2) == '?'
                }
                // Somebody forgot to close the tag.
                char == '<' -> return true
                char == '"' || char == '\'' -> {
                    val close = (indexOf(char, pos + 1) + 1).coerceAtMost(end)
                    if (coloredQuotes) {
                        takeTo(close, TokenType.String)
                    } else {
                        pos++
                        takeTo((close - 1).coerceAtLeast(pos), TokenType.String)
                        pos = close
                    }
                }
                char == '=' -> {
                    pos++
                    if (peek().isLetterOrDigit()) skipWhile { !it.isWhitespace() && it != '>' }
                }
                char.isLetter() || char in "@:#*[(_v" -> {
                    val from = pos
                    skipWhile { !it.isWhitespace() && it !in "=>/<\"'{" }
                    if (pos == from) pos++
                    tokens.add(from, pos, attributes)
                }
                readTemplate() -> Unit
                else -> pos++
            }
        }
        return true
    }

    private fun Scanner.readEntity() {
        val from = pos++
        skipWhile { it.isLetterOrDigit() || it == '#' }
        if (peek() == ';' && pos > from + 1) {
            pos++
            if (entities != null) tokens.add(from, pos, entities)
        }
    }
}

internal val HtmlGrammar: Grammar = MarkupGrammar(attributes = Constant, coloredQuotes = false)

internal val XmlGrammar: Grammar = MarkupGrammar(entities = Constant, embedsLanguages = false)

internal val VueGrammar: Grammar = MarkupGrammar(readTemplate = { startsWith("{{") && readBraces(2) })

internal val SvelteGrammar: Grammar = MarkupGrammar(readTemplate = { peek() == '{' && (readSvelteBlock() || readBraces(1)) })

/** Code in one or two braces. */
private fun Scanner.readBraces(count: Int): Boolean {
    pos += count
    embed(TypeScriptGrammar, indexOf("}".repeat(count)))
    pos = (pos + count).coerceAtMost(end)
    return true
}

/** `{#if foo}`, `{:else}`, `{/if}`, `{@html foo}` */
private fun Scanner.readSvelteBlock(): Boolean {
    if (peek(1) !in "#:/@") return false
    pos++
    val from = pos++
    skipWhile { it.isLetter() }
    tokens.add(from, pos, Keyword)
    embed(TypeScriptGrammar, indexOf('}'))
    pos = (pos + 1).coerceAtMost(end)
    return true
}
