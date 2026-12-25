package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

internal val KotlinGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}', variable = "$", type = Entity)
    cComments(nested = true)
    strings("\"\"\"", multiline = true, escape = null, interpolation = interpolation)
    strings("\"", interpolation = interpolation)
    strings("'")
    keywords(
        """abstract actual annotation as break by catch class companion const constructor continue crossinline data delegate do else
        enum expect external final finally for fun get if import in infix init inline inner interface internal is lateinit noinline
        object open operator out override package private protected public reified return sealed set suspend tailrec throw try
        typealias val value var vararg when where while""",
    )
    constantWords("true false null this super it")
    constantWords("Any Boolean Byte Char Double Float Int Long Nothing Short String UByte UInt ULong UShort Unit")
    constantWords("Array BooleanArray ByteArray CharArray DoubleArray FloatArray IntArray LongArray ShortArray")
    declaresPath("package", Entity)
    declares("class interface object typealias", Entity)
    declaresFunctions("fun", Entity)
    operators("+-*/%=<>!&|?:", Keyword)
    constants = Entity
    custom = { readBacktickName() || readKotlinPunctuation() || readSoftKeyword() }
}

/** `` `a name with spaces` `` */
private fun CodeLexer.readBacktickName(): Boolean = with(scanner) {
    if (peek() != '`') return false
    val limit = nearLineEnd()
    val close = indexOf('`', pos + 1, limit)
    if (close >= limit) return false
    takeTo(close + 1, if (lastWord == "fun") Entity else null)
    true
}

/** Angle brackets of type parameters and the colon in front of supertypes look like operators, but aren't. */
private fun CodeLexer.readKotlinPunctuation(): Boolean = with(scanner) {
    val isTypeBracket = when (peek()) {
        '<' -> !peek(1).let { it == ' ' || it == '=' }
        '>' -> peek(1).let { it in ".,)>({?:" || it == '\n' } || charAt(pos - 1) != ' ' && peek(1) == ' '
        else -> false
    }
    if (isTypeBracket) pos++
    isTypeBracket
}

/** Words such as `data` or `value` are only keywords in front of declarations, otherwise they are ordinary names. */
private fun CodeLexer.readSoftKeyword(): Boolean = with(scanner) {
    if (!peek().isLowerCase()) return false
    val wordEnd = nameEnd()
    val word = text.substring(pos, wordEnd)
    if (word !in softKeywords) return false
    val next = skipBlanks(wordEnd)
    val isKeyword = next > wordEnd && syntax.startsName(charAt(next)) ||
        (word == "get" || word == "set" || word == "init" || word == "constructor") && isFirstInLine() && charAt(next) in "({"
    if (isKeyword) return false
    take(word.length, null)
    expressionExpected = false
    true
}

private val softKeywords = setOf(
    "actual", "annotation", "by", "companion", "constructor", "data", "delegate", "expect", "external", "final", "get", "infix", "init",
    "inline", "inner", "open", "operator", "out", "set", "value", "where",
)

internal val JavaGrammar = codeGrammar {
    cComments()
    strings("\"\"\"", multiline = true)
    strings("\"", "'")
    annotations("@", Constant)
    keywords(
        """abstract assert break case catch class const continue default do else enum exports extends final finally for goto if
        implements import instanceof interface module native new non-sealed opens package permits private protected provides public
        record requires return sealed static strictfp switch synchronized throw throws transient try uses volatile while with yield""",
    )
    constantWords("true false null")
    calls = Entity
    constants = Constant
    constructorCalls = null
    custom = { readConstructorCall() }
}

/** Names of types keep the default color, also where they are followed by parentheses. */
private fun CodeLexer.readConstructorCall(): Boolean = with(scanner) {
    if (!peek().isUpperCase() || charAt(pos - 1) == '.') return false
    val index = nameEnd()
    if (charAt(index) != '(') return false
    takeTo(index, null)
    expressionExpected = false
    true
}

internal val GroovyGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}', variable = "$")
    cComments()
    strings("\"\"\"", multiline = true, interpolation = interpolation)
    strings("'''", multiline = true)
    strings("\"", interpolation = interpolation)
    strings("'")
    annotations("@", Keyword)
    keywords(
        """abstract as assert break case catch class const continue def default do else enum extends final finally for goto if
        implements import in instanceof interface native new package private protected public return static super switch
        synchronized threadsafe throw throws trait transient try var volatile while
        boolean byte char double float int long short void String""",
    )
    constantWords("true false null this println print each collect")
    declares("class interface enum trait", Entity)
    declaresFunctions("def void", Entity)
    operators("+-*/%=<>!&|^~?", Keyword)
    keys = Constant
    constants = Constant
    regexLiterals = true
}

internal val ScalaGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}', variable = "$")
    cComments(nested = true)
    strings("\"\"\"", "raw\"\"\"", multiline = true, escape = null)
    strings("s\"\"\"", "f\"\"\"", multiline = true, escape = null, interpolation = interpolation)
    strings("s\"", "f\"", interpolation = interpolation)
    strings("\"", "raw\"")
    keywords(
        """abstract case catch class def derives do else end enum export extends extension final finally for forSome given if implicit
        import inline infix lazy macro match new object opaque open override package private protected return sealed throw trait
        transparent try type using val var while with yield""",
    )
    constantWords("true false null this super")
    declaresFunctions("def", Entity)
    declares("val var given", Variable)
    declaresPath("package", Entity)
    operators("+-*/%=<>!&|^~:@", Keyword)
    capitalized = Entity
    constructorCalls = Entity
    custom = {
        // `x: Int` has a plain colon, `): Int` one in the color of keywords.
        val isPlainColon = scanner.peek() == ':' && scanner.peek(1) != ':' && scanner.charAt(scanner.pos - 1).isLetterOrDigit()
        if (isPlainColon) scanner.pos++
        isPlainColon || readCharacter()
    }
}

/** `'a'`, but not symbols such as `'foo`. */
private fun CodeLexer.readCharacter(): Boolean = with(scanner) {
    val length = if (peek() != '\'') 0 else if (peek(1) == '\\' && peek(3) == '\'') 4 else if (peek(2) == '\'') 3 else 0
    if (length > 0) take(length, TokenType.String)
    length > 0
}
