package io.github.kuucheen.bettergithub.core.code.syntax

/** Describes a programming language for [CodeLexer]. The functions and properties are used like a small DSL, see [codeGrammar]. */
internal class CodeSyntax {
    private val words = HashMap<String, TokenType>()
    private val declarations = HashMap<String, Declaration>()
    private val rules = arrayOfNulls<MutableList<Rule>>(ASCII)
    private var operatorChars = ""

    var ignoreCase = false

    /** Characters besides letters, digits and `_` that names may contain. */
    var nameChars = ""

    /** Characters that names may contain, but not start with. */
    var innerNameChars = ""

    /** `foo(`, also after a dot unless [methodCalls] is set. */
    var calls: TokenType? = null
    var methodCalls: TokenType? = null

    /** `Foo(`, if it differs from [calls]. */
    var constructorCalls: TokenType? = null

    /** Whether there may be a space between a name and its arguments. */
    var spaceBeforeArguments = false

    /** `.foo`, and also `->foo` and `::foo` if [arrowMembers] is set. */
    var members: TokenType? = null
    var arrowMembers = false

    /** `foo:` directly inside of braces. */
    var keys: TokenType? = null

    /** `FOO_BAR` */
    var constants: TokenType? = null

    /** `Foo` */
    var capitalized: TokenType? = null

    var operatorType: TokenType? = null
        private set

    /** Whether `/…/` is a regular expression where a value is expected. */
    var regexLiterals = false

    /** A character that groups digits, besides `_`. */
    var digitSeparator: Char? = null

    /** Handles what the rest can't express. Returns false if it doesn't apply at the current position. */
    var custom: (CodeLexer.() -> Boolean)? = null

    fun keywords(list: String) = words(TokenType.Keyword, list)

    fun constantWords(list: String) = words(TokenType.Constant, list)

    fun words(type: TokenType, list: String) {
        list.split(' ', '\n').filter { it.isNotEmpty() }.forEach { words[it] = type }
    }

    /** The name behind these keywords gets the color [type]. */
    fun declares(keywords: String, type: TokenType?) = keywords.split(' ').forEach { declarations[it] = Declaration(type) }

    /** The first name followed by parentheses behind these keywords gets the color [type]. */
    fun declaresFunctions(keywords: String, type: TokenType?) =
        keywords.split(' ').forEach { declarations[it] = Declaration(type, isFunction = true) }

    /** The dotted name behind these keywords gets the color [type]. */
    fun declaresPath(keywords: String, type: TokenType) =
        keywords.split(' ').forEach { declarations[it] = Declaration(type, isPath = true) }

    fun operators(chars: String, type: TokenType) {
        operatorChars = chars
        operatorType = type
    }

    /** `//`, `/* */` */
    fun cComments(nested: Boolean = false) {
        lineComment("//")
        blockComment("/*", "*/", nested)
    }

    fun lineComment(open: String, type: TokenType = TokenType.Comment, onlyAfterSpace: Boolean = false) =
        rule(LineRule(open, type, onlyAfterSpace))

    fun blockComment(open: String, close: String, nested: Boolean = false, type: TokenType = TokenType.Comment) =
        rule(BlockRule(open, close, nested, type))

    /** Strings that start with one of [opens] and end with the same quotes. Letters in front of the quotes are allowed. */
    fun strings(
        vararg opens: String,
        close: String? = null,
        multiline: Boolean = false,
        escape: Char? = '\\',
        doubled: Boolean = false,
        type: TokenType = TokenType.String,
        interpolation: Interpolation? = null,
    ) = opens.forEach { open ->
        val quotes = open.trimStart { it.isLetter() || it == '$' || it == '@' }
        rule(StringRule(open, close ?: quotes, multiline, escape, doubled, type, interpolation))
    }

    /** `@Foo` */
    fun annotations(open: String, type: TokenType?) = rule(PrefixRule(open, type))

    /** `$foo` */
    fun variables(open: String, type: TokenType?) = rule(PrefixRule(open, type))

    /** `<<EOF` up to a line that only consists of `EOF`. */
    fun heredocs(open: String, interpolation: Interpolation? = null) = rule(HeredocRule(open, interpolation))

    private fun rule(rule: Rule) {
        val first = rule.open[0].code
        val list = rules[first] ?: mutableListOf<Rule>().also { rules[first] = it }
        list += rule
        list.sortByDescending { it.open.length }
    }

    fun rulesFor(char: Char): List<Rule>? = if (char.code < ASCII) rules[char.code] else null

    fun word(word: String): TokenType? = words[if (ignoreCase) word.lowercase() else word]

    fun declaration(word: String): Declaration? = declarations[if (ignoreCase) word.lowercase() else word]

    fun startsName(char: Char) = char.isLetter() || char == '_' || char in nameChars

    fun continuesName(char: Char) = char.isLetterOrDigit() || char == '_' || char in nameChars || char in innerNameChars

    fun isOperator(char: Char) = char in operatorChars

    private companion object {
        const val ASCII = 128
    }
}

internal class Declaration(val type: TokenType?, val isFunction: Boolean = false, val isPath: Boolean = false)

/** Code inside of strings: `${foo}` and, if there is a [variable] prefix, `$foo`. */
internal class Interpolation(
    val open: String,
    val close: Char,
    val variable: String? = null,
    /** The color of [open], [close] and `$foo`. */
    val type: TokenType? = null,
)

internal fun codeGrammar(describe: CodeSyntax.() -> Unit): Grammar {
    val syntax = CodeSyntax().apply(describe)
    return Grammar { CodeLexer(syntax, it).run() }
}
