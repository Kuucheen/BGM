package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

internal val SwiftGrammar = codeGrammar {
    val interpolation = Interpolation("\\(", ')')
    cComments(nested = true)
    strings("#\"", close = "\"#", escape = null)
    strings("\"\"\"", multiline = true, interpolation = interpolation)
    strings("\"", interpolation = interpolation)
    annotations("@", Constant)
    keywords(
        """actor any as associatedtype async await borrowing break case catch class consuming continue convenience default defer deinit do
        dynamic else enum extension fallthrough fileprivate final for func get guard if import in indirect infix inout internal is
        isolated lazy let macro mutating nonisolated nonmutating open operator optional override postfix precedencegroup prefix private
        protocol public repeat required rethrows return set some static struct subscript switch throw throws try typealias unowned
        var weak where while willSet didSet""",
    )
    keywords("#if #else #elseif #endif #available #unavailable #selector #keyPath #Preview #warning #error")
    constantWords("true false nil")
    declaresFunctions("func", Entity)
    operators("+-*/%=<>!&|^~?", Constant)
    calls = Entity
    nameChars = "#"
}

internal val DartGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}', variable = "$")
    cComments(nested = true)
    strings("r'''", "r\"\"\"", multiline = true, escape = null)
    strings("'''", "\"\"\"", multiline = true, interpolation = interpolation)
    strings("r'", "r\"", escape = null)
    strings("'", "\"", interpolation = interpolation)
    annotations("@", Keyword)
    keywords(
        """abstract as assert async await base break case catch class const continue covariant default deferred do else enum export
        extends extension external factory final finally for get if implements import in interface is late library mixin new on operator
        part required rethrow return sealed set static switch sync throw try typedef var void when while with yield""",
    )
    constantWords("true false null this super bool double dynamic int num")
    operators("+-*/%=<>!&|^~?", Keyword)
    calls = Entity
    constructorCalls = Constant
    capitalized = Constant
}

private val pythonPrefixes = listOf("", "b", "B", "u", "U")
private val rawPythonPrefixes = listOf("r", "R", "br", "bR", "Br", "BR", "rb", "rB", "Rb", "RB")
private val formatPythonPrefixes = listOf("f", "F", "fr", "fR", "Fr", "FR", "rf", "rF", "Rf", "RF", "t", "T")

internal val PythonGrammar = codeGrammar {
    lineComment("#")
    val interpolation = Interpolation("{", '}')
    for (quotes in listOf("\"\"\"", "'''", "\"", "'")) {
        val multiline = quotes.length == 3
        // Raw strings also skip the character behind a backslash, it only stays in the value.
        (pythonPrefixes + rawPythonPrefixes).forEach { strings(it + quotes, multiline = multiline) }
        formatPythonPrefixes.forEach { strings(it + quotes, multiline = multiline, interpolation = interpolation) }
    }
    annotations("@", Entity)
    keywords(
        """as assert async await break case class continue def del elif else except finally for from global if import lambda match
        nonlocal pass raise return try type while with yield""",
    )
    constantWords("True False None and in is not or NotImplemented Ellipsis")
    declaresFunctions("def", Entity)
    declares("class", Variable)
    operators("+-*/%=<>!&|^~", Constant)
    calls = Entity
    members = Constant
    constants = Constant
    capitalized = Variable
    custom = { readPlainWord("match", "case", "type") }
}

/** Skips words that are only keywords at the start of a statement, and are names everywhere else. */
private fun CodeLexer.readPlainWord(vararg words: String): Boolean = with(scanner) {
    val word = words.firstOrNull { startsWith(it) && !syntax.continuesName(peek(it.length)) } ?: return false
    val next = charAt(skipBlanks(pos + word.length))
    if (isFirstInLine() && next !in "=.,:)" && charAt(pos + word.length) == ' ') return false
    pos += word.length
    expressionExpected = false
    true
}

private val rubyInterpolation = Interpolation("#{", '}')

internal val RubyGrammar = codeGrammar {
    lineComment("#")
    blockComment("=begin", "=end")
    strings("\"", "`", multiline = true, interpolation = rubyInterpolation)
    strings("'", multiline = true)
    variables("@@", Constant)
    variables("@", Constant)
    variables("$", null)
    keywords(
        """BEGIN END alias begin break case class def defined? do else elsif end ensure for if in module next redo rescue retry return
        then undef unless until when while yield""",
    )
    constantWords("true false nil __FILE__ __LINE__ __method__")
    words(
        Entity,
        """alias_method attr_accessor attr_reader attr_writer catch extend fail format include lambda loop p prepend print private
        private_class_method private_constant proc protected public puts raise refine require require_relative sprintf throw using""",
    )
    declares("def", Entity)
    declares("class", Variable)
    declares("module", Constant)
    innerNameChars = "?!"
    operators("+-*/%=<>!&|^~?", Constant)
    calls = Entity
    members = Entity
    constants = Constant
    capitalized = Variable
    regexLiterals = true
    custom = { readRubySymbol() || readPercentLiteral() || (scanner.startsWith("<<") && readRubyHeredoc()) }
}

private val rubyHeredoc = HeredocRule("<<", rubyInterpolation)

/** `<<~TEXT`. Without the `~`, `-` or quotes it is most likely an append. */
private fun CodeLexer.readRubyHeredoc(): Boolean {
    val next = scanner.peek(2)
    return (next in "~-\"'" || next.isUpperCase()) && rubyHeredoc.read(this)
}

/** `:symbol` and `key:` */
private fun CodeLexer.readRubySymbol(): Boolean = with(scanner) {
    if (peek() == ':') {
        if (peek(1) == ':' || charAt(pos - 1) == ':' || !(peek(1).isLetter() || peek(1) == '_' || peek(1) == '"')) {
            if (peek(1) == ':') pos++
            return false
        }
        val from = pos
        pos++
        if (peek() == '"') pos = indexOf('"', pos + 1) + 1 else skipWhile(syntax::continuesName)
        pos = pos.coerceAtMost(end)
        tokens.add(from, pos, TokenType.String)
        expressionExpected = false
        return true
    }
    if (!peek().isLetter() && peek() != '_') return false
    val index = nameEnd()
    if (charAt(index) != ':' || charAt(index + 1) == ':' || charAt(index + 1).isLetterOrDigit()) return false
    takeTo(index, TokenType.String)
    pos++
    expressionExpected = true
    true
}

/** `%w[a b]`, `%i(a b)`, `%q{…}` */
private fun CodeLexer.readPercentLiteral(): Boolean = with(scanner) {
    if (peek() != '%' || !expressionExpected) return false
    val open = pos + if (peek(1) in "wWiIqQrx") 2 else 1
    val close = when (charAt(open)) {
        '[' -> ']'
        '(' -> ')'
        '{' -> '}'
        '|' -> '|'
        else -> return false
    }
    takeTo(indexOf(close, open + 1) + 1, TokenType.String)
    expressionExpected = false
    true
}

private val phpInterpolation = Interpolation("{$", '}', variable = "$")

private val PhpCodeGrammar = codeGrammar {
    cComments()
    blockComment("#[", "]", type = Constant)
    lineComment("#")
    strings("\"", "`", multiline = true, interpolation = phpInterpolation)
    strings("'", multiline = true)
    heredocs("<<<", phpInterpolation)
    keywords(
        """abstract and as break callable case catch class clone const continue declare default do echo else elseif empty enddeclare
        endfor endforeach endif endswitch endwhile enum exit extends final finally fn for foreach function global goto if implements
        include include_once instanceof insteadof interface isset list match namespace new or print private protected public readonly
        require require_once return static switch throw trait try unset use var while xor yield""",
    )
    constantWords("true false null TRUE FALSE NULL")
    declaresFunctions("function", Entity)
    declaresPath("namespace use", Variable)
    declares("new", Variable)
    arrowMembers = true
    calls = Entity
    members = Constant
    constants = Constant
    custom = { readPhpVariable() }
}

/** GitHub only colors the dollar sign of variables. */
private fun CodeLexer.readPhpVariable(): Boolean = with(scanner) {
    if (peek() != '$') return false
    take(1, Constant)
    skipWhile { it.isLetterOrDigit() || it == '_' }
    expressionExpected = false
    true
}

/** HTML with code between `<?php` and `?>`. */
internal val PhpGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            val open = indexOf("<?")
            // A snippet without an opening tag is most likely only code.
            if (open == end && pos == start && !startsWith("<", skipSpaces())) return@with embed(PhpCodeGrammar, end)
            embed(HtmlGrammar, open)
            if (isAtEnd) break
            take(if (startsWith("<?php")) 5 else if (startsWith("<?=")) 3 else 2, TokenType.Tag)
            embed(PhpCodeGrammar, indexOf("?>"))
            take(2, TokenType.Tag)
        }
    }
}

private fun Scanner.skipSpaces(): Int {
    var index = pos
    while (charAt(index).isWhitespace()) index++
    return index
}

internal val PerlGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}', variable = "$")
    lineComment("#", onlyAfterSpace = true)
    blockComment("\n=pod", "\n=cut")
    blockComment("\n=head1", "\n=cut")
    strings("\"", "`", multiline = true, interpolation = interpolation)
    strings("'", multiline = true)
    variables("$", null)
    variables("@", null)
    variables("%", null)
    heredocs("<<", interpolation)
    keywords(
        """and cmp continue do else elsif eq for foreach ge given goto gt if last le local lt my ne next no not or our package redo
        require return say state sub unless until use when while x xor BEGIN END""",
    )
    constantWords(
        """abs bless chomp chop chr close defined delete die each eof eval exists exit grep join keys lc length map open ord pop print
        printf push quotemeta ref reverse scalar shift sort splice split sprintf substr uc undef unlink unshift values wantarray warn""",
    )
    declares("sub", Entity)
    declaresPath("package", Entity)
    regexLiterals = true
    custom = { readPerlQuote() }
}

/** `q(…)`, `qw/…/`, `m{…}`, `s/…/…/` */
private fun CodeLexer.readPerlQuote(): Boolean = with(scanner) {
    if (!peek().isLowerCase() || charAt(pos - 1).let { it.isLetterOrDigit() || it in "$@%_>{" }) return false
    val operator = perlQuotes.firstOrNull { startsWith(it) } ?: return false
    val open = charAt(pos + operator.length)
    if (open !in "([{</|!") return false
    val close = when (open) {
        '(' -> ')'
        '[' -> ']'
        '{' -> '}'
        '<' -> '>'
        else -> open
    }
    var index = pos + operator.length + 1
    var parts = if (operator == "s" || operator == "tr" || operator == "y") 2 else 1
    while (index < end && parts > 0) {
        when (text[index]) {
            '\\' -> index++
            close -> parts--
            '\n' -> if (operator[0] != 'q') return false
        }
        index++
    }
    takeTo(index, TokenType.String)
    expressionExpected = false
    true
}

private val perlQuotes = listOf("qw", "qq", "qr", "q", "m", "s", "tr", "y")

internal val LuaGrammar = codeGrammar {
    blockComment("--[[", "]]")
    blockComment("--[=[", "]=]")
    lineComment("--")
    strings("[[", close = "]]", multiline = true, escape = null)
    strings("[=[", close = "]=]", multiline = true, escape = null)
    strings("\"", "'")
    keywords("and break do else elseif end for function goto if in local not or repeat return then until while")
    constantWords("true false nil self")
    constantWords(
        """assert error getmetatable ipairs next pairs pcall print rawequal rawget rawset require select setmetatable tonumber
        tostring type unpack xpcall""",
    )
    operators("+-*/%=<>~#^", Keyword)
    declaresPath("function", Entity)
    custom = { readConcatenation() }
    methodCalls = Constant
}

private fun CodeLexer.readConcatenation(): Boolean = with(scanner) {
    if (!startsWith("..") || peek(2) == '.') return false
    take(2, Keyword)
    true
}

internal val RGrammar = codeGrammar {
    lineComment("#")
    strings("\"", "'", "`", multiline = true)
    keywords("break else for function if in next repeat return while")
    constantWords("TRUE FALSE NULL NA NaN Inf T F")
    operators("+-*/=<>!&|^~$", Keyword)
    nameChars = "."
    custom = { readRFunctionName() }
}

/** `foo <- function(x)` */
private fun CodeLexer.readRFunctionName(): Boolean = with(scanner) {
    if (!peek().isLetter()) return false
    val index = nameEnd()
    val arrow = skipBlanks(index)
    if (!startsWith("<-", arrow) && charAt(arrow) != '=') return false
    val value = skipBlanks(arrow + if (charAt(arrow) == '=') 1 else 2)
    if (!startsWith("function", value)) return false
    takeTo(index, Entity)
    true
}

internal val JuliaGrammar = codeGrammar {
    val interpolation = Interpolation("$(", ')', variable = "$", type = Constant)
    blockComment("#=", "=#", nested = true)
    lineComment("#")
    strings("\"\"\"", multiline = true, interpolation = interpolation)
    strings("r\"", "raw\"", "b\"", "v\"", multiline = true, escape = null)
    strings("\"", "`", multiline = true, interpolation = interpolation)
    annotations("@", Constant)
    keywords(
        """abstract baremodule begin break catch const continue do else elseif end export finally for function global if import in isa
        let local macro module mutable primitive quote return struct try type using where while""",
    )
    constantWords("true false nothing missing Inf NaN pi")
    declaresFunctions("function macro", Entity)
    innerNameChars = "!"
    operators("+-*/\\%=<>!&|^~?:.", Keyword)
    capitalized = Constant
    custom = { readJuliaSymbol() || readCharacterLiteral() || readShortFunction() || readPlainDot() }
}

/** `:symbol` */
private fun CodeLexer.readJuliaSymbol(): Boolean = with(scanner) {
    if (peek() != ':' || !peek(1).isLetter() || !expressionExpected || charAt(pos - 1) == ':') return false
    val from = pos++
    skipWhile(syntax::continuesName)
    tokens.add(from, pos, Constant)
    expressionExpected = false
    true
}

private fun CodeLexer.readCharacterLiteral(): Boolean = with(scanner) {
    if (peek() != '\'') return false
    val length = if (peek(1) == '\\') indexOf('\'', pos + 2) + 1 - pos else if (peek(2) == '\'') 3 else 0
    if (length !in 1..12) return false
    take(length, TokenType.String)
    true
}

/** `f(x) = x^2` */
private fun CodeLexer.readShortFunction(): Boolean = with(scanner) {
    if (!peek().isLetter() || !isFirstInLine()) return false
    val index = nameEnd()
    if (charAt(index) != '(') return false
    val lineEnd = lineEnd()
    val close = text.indexOf(") = ", index)
    if (close !in index until lineEnd) return false
    takeTo(index, Entity)
    true
}

/** The dot of `foo.bar` is no operator, the one of `.+` is. */
private fun CodeLexer.readPlainDot(): Boolean = with(scanner) {
    if (peek() != '.' || !(peek(1).isLetter() || peek(1) == '(')) return false
    pos++
    true
}
