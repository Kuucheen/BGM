package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Variable

/** Clojure, and other Lisps that are similar enough. */
internal val LispGrammar = Grammar { scanner ->
    with(scanner) {
        var isFirst = false
        var definesName = false
        while (!isAtEnd) {
            val char = peek()
            when {
                char == ';' -> takeTo(lineEnd(), TokenType.Comment)
                startsWith("#|") -> takeTo(indexOf("|#") + 2, TokenType.Comment)
                char == '"' -> readLispString()
                char == '(' -> {
                    pos++
                    isFirst = true
                    continue
                }
                char == '\\' -> {
                    val from = pos
                    pos = (pos + 2).coerceAtMost(end)
                    skipWhile { it.isLetterOrDigit() }
                    tokens.add(from, pos, TokenType.String)
                }
                char.isLispName() -> {
                    val from = pos
                    skipWhile { it.isLispName() }
                    val word = text.substring(from, pos)
                    val type = when {
                        char == ':' || char.isDigit() || char == '-' && word.length > 1 && word[1].isDigit() -> Constant
                        word in lispConstants -> Constant
                        definesName && !word.startsWith('^') -> Entity
                        isFirst && (word in lispKeywords || word.startsWith("def")) -> Keyword
                        isFirst -> Entity
                        else -> null
                    }
                    if (type != null) tokens.add(from, pos, type)
                    if (!word.startsWith('^')) definesName = isFirst && (word.startsWith("def") || word == "ns")
                }
                else -> pos++
            }
            if (!char.isWhitespace()) isFirst = false
        }
    }
}

private fun Scanner.readLispString() {
    val from = pos++
    while (!isAtEnd && text[pos] != '"') pos = (pos + if (text[pos] == '\\') 2 else 1).coerceAtMost(end)
    pos = (pos + 1).coerceAtMost(end)
    tokens.add(from, pos, TokenType.String)
}

private fun Char.isLispName() = isLetterOrDigit() || this in "-_*+!?<>=/.:&%$^|"

private val lispConstants = setOf("true", "false", "nil", "t")

private val lispKeywords = setOf(
    "ns", "let", "let*", "letrec", "if", "if-let", "if-not", "when", "when-let", "when-not", "cond", "condp", "case", "do", "doseq",
    "dotimes",
    "for", "loop", "recur", "fn", "lambda", "throw", "try", "catch", "finally", "and", "or", "not", "require", "import", "use", "quote",
    "set!", "setq", "progn", "begin", "unless", "->", "->>", "new", "var", "binding", "with-open", "provide",
)

internal val ElixirGrammar = codeGrammar {
    val interpolation = Interpolation("#{", '}')
    lineComment("#")
    strings("\"\"\"", "'''", multiline = true, interpolation = interpolation)
    strings("\"", "'", multiline = true, interpolation = interpolation)
    keywords(
        """after alias and case catch cond def defcallback defdelegate defexception defguard defguardp defimpl defmacro defmacrop defmodule
        defoverridable defp defprotocol defstruct do else end fn for if import in not or quote raise receive require rescue try unless
        unquote
        use when with""",
    )
    constantWords("true false nil __MODULE__ __DIR__ __ENV__")
    declares("def defp defmacro defmacrop defguard defdelegate", Entity)
    declaresPath("defmodule defimpl defprotocol", Entity)
    annotations("@", Constant)
    operators("+-*/=<>!&|^~.", Keyword)
    innerNameChars = "?!"
    calls = Entity
    capitalized = Constant
    custom = { readElixirAtom() || readElixirKey() || readSigil() }
}

/** `:foo` and `:"foo"` */
private fun CodeLexer.readElixirAtom(): Boolean = with(scanner) {
    if (peek() != ':' || charAt(pos - 1) == ':') return false
    if (peek(1) == '"') {
        takeTo(indexOf('"', pos + 2, limit = lineEnd()) + 1, Constant)
        return true
    }
    if (!peek(1).let { it.isLetter() || it == '_' }) return false
    val from = pos++
    skipWhile(syntax::continuesName)
    tokens.add(from, pos, Constant)
    true
}

/** `foo: 1` */
private fun CodeLexer.readElixirKey(): Boolean = with(scanner) {
    val nameEnd = nameEnd()
    if (nameEnd == pos || charAt(nameEnd) != ':' || !charAt(nameEnd + 1).isWhitespace()) return false
    takeTo(nameEnd + 1, Constant)
    true
}

/** `~r/foo/i`, `~w(a b)` and `~S"""foo"""` */
private fun CodeLexer.readSigil(): Boolean = with(scanner) {
    if (peek() != '~' || !peek(1).isLetter()) return false
    val open = peek(2)
    val opening = if (startsWith("\"\"\"", pos + 2)) "\"\"\"" else open.toString()
    val closing = when (open) {
        '(' -> ")"
        '[' -> "]"
        '{' -> "}"
        '<' -> ">"
        '/', '|', '"', '\'' -> opening
        else -> return false
    }
    var index = pos + 2 + opening.length
    while (index < end && !startsWith(closing, index)) index += if (text[index] == '\\') 2 else 1
    index += closing.length
    while (charAt(index).isLetter()) index++
    takeTo(index, TokenType.String)
    true
}

internal val ErlangGrammar = codeGrammar {
    lineComment("%")
    strings("\"", multiline = true)
    strings("'")
    keywords(
        """after and andalso band begin bnot bor bsl bsr bxor case catch div end fun if maybe not of or orelse receive rem try when
        xor else""",
    )
    constantWords("true false undefined ok error")
    variables("?", Constant)
    operators("+-*/=<>!|:", Keyword)
    innerNameChars = "@"
    calls = Entity
    custom = { readErlangAttribute() }
}

/** `-module(foo).` */
private fun CodeLexer.readErlangAttribute(): Boolean = with(scanner) {
    if (peek() != '-' || !peek(1).isLowerCase() || !isFirstInLine()) return false
    val from = pos++
    skipWhile { it.isLetter() || it == '_' }
    tokens.add(from, pos, Keyword)
    true
}

/** `'a'`, but not the type variable `'a` or the name `a'`. */
private fun CodeLexer.readCharacter(): Boolean = with(scanner) {
    if (peek() != '\'') return false
    val close = if (peek(1) == '\\') indexOf('\'', pos + 3, nearLineEnd()) else pos + 2
    if (charAt(close) != '\'' || close > pos + 10) return false
    takeTo(close + 1, TokenType.String)
    true
}

internal val HaskellGrammar = codeGrammar {
    lineComment("--")
    blockComment("{-#", "#-}", type = Keyword)
    blockComment("{-", "-}", nested = true)
    strings("\"")
    keywords(
        """as case class data default deriving do else family forall foreign hiding if import in infix infixl infixr instance let mdo module
        newtype of pattern proc qualified rec then type where""",
    )
    declaresPath("module", Entity)
    operators("+-*/=<>!&|:.$?@^~\\%", Keyword)
    innerNameChars = "'"
    capitalized = Constant
    custom = { readCharacter() || readHaskellSignature() }
}

/** The name in `foo :: Int` */
private fun CodeLexer.readHaskellSignature(): Boolean = with(scanner) {
    if (!peek().isLowerCase() || !isFirstInLine()) return false
    val nameEnd = nameEnd()
    if (!startsWith("::", skipBlanks(nameEnd))) return false
    takeTo(nameEnd, Entity)
    true
}

internal val OCamlGrammar = codeGrammar {
    blockComment("(*", "*)", nested = true)
    strings("\"", multiline = true)
    keywords(
        """and as assert asr begin class constraint do done downto else end exception external for fun function functor if in include
        inherit
        initializer land lazy let lor lsl lsr lxor match method mod module mutable new nonrec object of open or private rec sig struct then
        to try type val virtual when while with""",
    )
    constantWords("true false")
    declares("let val method external rec", Entity)
    operators("+-*/=<>!&|:@^~?%", Keyword)
    innerNameChars = "'"
    capitalized = Constant
    custom = { readCharacter() }
}

internal val FSharpGrammar = codeGrammar {
    lineComment("//")
    blockComment("(*", "*)", nested = true)
    strings("\"\"\"", multiline = true, escape = null)
    strings("$\"", interpolation = Interpolation("{", '}'))
    strings("@\"", multiline = true, escape = null, doubled = true)
    strings("\"", multiline = true)
    keywords(
        """abstract and as assert async base begin class default delegate do done downcast downto elif else end exception extern finally
        fixed
        for fun function global if in inherit inline interface internal lazy let match member module mutable namespace new not null of
        open or
        override private public rec return seq sig static struct task then to try type upcast use val void when while with yield""",
    )
    constantWords("true false")
    declares("let rec type inline", Entity)
    declaresPath("module namespace", Entity)
    operators("+-*/=<>!&|:@^~?%", Keyword)
    innerNameChars = "'"
    custom = { readCharacter() || readFSharpAttribute() }
}

/** `[<Literal>]` */
private fun CodeLexer.readFSharpAttribute(): Boolean = with(scanner) {
    if (!startsWith("[<")) return false
    val limit = nearLineEnd()
    val close = indexOf(">]", limit = limit)
    if (close >= limit) return false
    pos += 2
    takeTo(close, Entity)
    pos += 2
    true
}

internal val NixGrammar = codeGrammar {
    val interpolation = Interpolation("\${", '}')
    lineComment("#")
    blockComment("/*", "*/")
    strings("''", multiline = true, escape = null, interpolation = interpolation)
    strings("\"", multiline = true, interpolation = interpolation)
    keywords("let in with rec inherit if then else assert or")
    constantWords("true false null builtins import throw abort map toString")
    operators("+-*=<>!&|?@", Keyword)
    innerNameChars = "-'"
    custom = { readNixAttribute() || readNixPath() }
}

/** The path in `foo.bar = 1;` */
private fun CodeLexer.readNixAttribute(): Boolean = with(scanner) {
    if (nameEnd() == pos || charAt(pos - 1) == '.') return false
    var index = pos
    while (syntax.continuesName(charAt(index)) || charAt(index) == '.') index++
    val next = skipBlanks(index)
    if (charAt(next) != '=' || charAt(next + 1) == '=') return false
    takeTo(index, Variable)
    true
}

/** `./foo.nix`, `../foo` and `<nixpkgs>` */
private fun CodeLexer.readNixPath(): Boolean = with(scanner) {
    if (peek() == '<' && peek(1).isLetter()) {
        val limit = nearLineEnd()
        val close = indexOf('>', limit = limit)
        if (close >= limit) return false
        takeTo(close + 1, TokenType.String)
        return true
    }
    if (!startsWith("./") && !startsWith("../")) return false
    var index = pos
    while (charAt(index).isLetterOrDigit() || charAt(index) in "./_-+") index++
    takeTo(index, TokenType.String)
    true
}
