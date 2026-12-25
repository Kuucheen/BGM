package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Constant
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Entity
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType.Keyword

internal val ShellGrammar = Grammar { ShellReader(it).readCommands() }

/** Bash, Zsh and other shells, where the meaning of a word depends on its place in the command. */
private class ShellReader(private val scanner: Scanner) {
    private class Heredoc(val name: String, val expands: Boolean)

    private val heredocs = ArrayList<Heredoc>()

    /** Whether the next word is the name of a command. */
    private var isCommand = true
    private var previousWord = ""

    /** How many commands contain the current one: `$(foo $(bar))`. */
    private var nesting = 0

    /** Reads until the end, or up to the parenthesis or backtick [closing]. */
    fun readCommands(closing: Char? = null): Unit = with(scanner) {
        var depth = 0
        while (!isAtEnd) {
            val char = peek()
            when {
                char == closing && depth == 0 -> return
                char == '\n' -> {
                    pos++
                    isCommand = true
                    if (heredocs.isNotEmpty()) readHeredocs()
                }
                char.isWhitespace() -> pos++
                char == '#' && charAt(pos - 1).let { it.isWhitespace() || it in "\u0000;(" } -> takeTo(lineEnd(), TokenType.Comment)
                char == '\'' || char == '"' -> readQuotes(char)
                char == '$' -> readExpansion()
                char == '`' -> {
                    take(1, TokenType.String)
                    isCommand = true
                }
                startsWith("<<") && peek(2) != '<' -> readHeredocStart()
                char in "|&;<>" -> {
                    if (char != '<' && char != '>') isCommand = true
                    take(1, if (char == ';') null else Keyword)
                }
                char == '(' || char == ')' || char == '{' || char == '}' -> {
                    if (char == '(') depth++ else if (char == ')') depth--
                    isCommand = true
                    pos++
                }
                else -> readWord()
            }
        }
    }

    private fun Scanner.readWord() {
        val from = pos
        while (!isAtEnd && !text[pos].isWhitespace() && text[pos] !in "|&;<>(){}\"'$`=") {
            pos = (pos + if (text[pos] == '\\') 2 else 1).coerceAtMost(end)
        }
        if (pos == from) return take(1, Keyword.takeIf { peek() == '=' })
        val word = text.substring(from, pos)
        val isStandalone = peek() != '='
        val type = when {
            startsWith("()") || previousWord == "function" -> Entity
            !isStandalone -> null
            word == "in" && !isCommand -> Keyword
            word in testOperators -> Keyword
            !isCommand -> null
            word in keywords -> Keyword
            word in builtins -> Constant
            else -> null
        }
        if (type != null) tokens.add(from, pos, type)
        isCommand = isCommand && (type == Keyword && word !in keywordsWithNames || !isStandalone)
        previousWord = word
    }

    private fun Scanner.readQuotes(quote: Char) {
        isCommand = false
        var from = pos++
        while (!isAtEnd && text[pos] != quote) {
            if (quote == '"' && text[pos] == '$' && peek(1).let { it.isLetterOrDigit() || it in "_{(@*#?!" }) {
                tokens.add(from, pos, TokenType.String)
                readExpansion()
                from = pos
            } else {
                pos = (pos + if (quote == '"' && text[pos] == '\\') 2 else 1).coerceAtMost(end)
            }
        }
        pos = (pos + 1).coerceAtMost(end)
        tokens.add(from, pos, TokenType.String)
    }

    /** `$foo`, `${foo:-bar}`, `$(foo)`, `$((1 + 2))` and `$'foo'` */
    private fun Scanner.readExpansion() {
        pos++
        when (val char = peek()) {
            '\'' -> readQuotes(char)
            '(' -> {
                pos++
                if (nesting >= MAX_NESTING) return
                val wasCommand = isCommand
                isCommand = true
                nesting++
                readCommands(closing = ')')
                nesting--
                isCommand = wasCommand
                if (!isAtEnd) pos++
            }
            '{' -> {
                var depth = 0
                do {
                    if (peek() == '{') depth++ else if (peek() == '}') depth--
                    pos++
                } while (depth > 0 && !isAtEnd)
            }
            else -> if (char.isLetter() || char == '_') skipWhile { it.isLetterOrDigit() || it == '_' } else if (!char.isWhitespace()) pos++
        }
        pos = pos.coerceAtMost(end)
        isCommand = false
    }

    private fun Scanner.readHeredocStart() {
        take(2, Keyword)
        if (peek() == '-') take(1, Keyword)
        pos = skipBlanks()
        val quote = peek().takeIf { it == '\'' || it == '"' || it == '\\' }
        if (quote != null) pos++
        val from = pos
        skipWhile { it.isLetterOrDigit() || it == '_' }
        if (pos > from) heredocs += Heredoc(text.substring(from, pos), expands = quote == null)
        tokens.add(from, pos, Keyword)
        if (quote != null && peek() == quote) pos++
    }

    private fun Scanner.readHeredocs() {
        heredocs.forEach { heredoc ->
            while (!isAtEnd) {
                val lineEnd = lineEnd()
                if (text.substring(pos, lineEnd).trim() == heredoc.name) {
                    takeTo(lineEnd, Keyword)
                    pos = (pos + 1).coerceAtMost(end)
                    break
                }
                readHeredocLine((lineEnd + 1).coerceAtMost(end), heredoc.expands)
            }
        }
        heredocs.clear()
        isCommand = true
    }

    private fun Scanner.readHeredocLine(target: Int, expands: Boolean) {
        var from = pos
        while (pos < target) {
            if (expands && text[pos] == '$' && peek(1).let { it.isLetter() || it in "_{(" }) {
                tokens.add(from, pos, TokenType.String)
                readExpansion()
                from = pos
            } else {
                pos += if (text[pos] == '\\' && pos + 1 < target) 2 else 1
            }
        }
        if (pos > from) tokens.add(from, pos, TokenType.String)
    }

    private companion object {
        const val MAX_NESTING = 24
        val keywords = setOf(
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac", "select", "function", "time", "!",
            "export", "local", "declare", "typeset", "readonly", "return", "[[", "]]",
        )

        /** After these comes a name instead of a command. */
        val keywordsWithNames = setOf("for", "case", "select", "function", "export", "local", "declare", "typeset", "readonly", "return")
        val builtins = setOf(
            ".", ":", "[", "alias", "bg", "bind", "break", "builtin", "cd", "command", "continue", "dirs", "disown", "echo", "enable",
            "eval",
            "exec", "exit", "false", "fg", "getopts", "hash", "jobs", "kill", "let", "mapfile", "popd", "printf", "pushd", "pwd", "read",
            "set", "setopt", "shift", "shopt", "source", "test", "trap", "true", "type", "ulimit", "umask", "unalias", "unset", "wait",
        )
        val testOperators = setOf("-eq", "-ne", "-lt", "-le", "-gt", "-ge", "=~", "==", "!=", "]]")
    }
}

private val powerShellOperators = setOf(
    "-and", "-or", "-not", "-xor", "-eq", "-ne", "-gt", "-ge", "-lt", "-le", "-like", "-notlike", "-match", "-notmatch", "-contains",
    "-notcontains", "-in", "-notin", "-replace", "-split", "-join", "-is", "-isnot", "-as", "-f", "-ceq", "-ieq", "-band", "-bor",
)

internal val PowerShellGrammar = codeGrammar {
    val interpolation = Interpolation("$(", ')', variable = "$")
    ignoreCase = true
    blockComment("<#", "#>")
    lineComment("#")
    strings("@\"", close = "\"@", multiline = true, interpolation = interpolation)
    strings("@'", close = "'@", multiline = true, escape = null)
    strings("\"", multiline = true, escape = '`', interpolation = interpolation)
    strings("'", multiline = true, escape = null, doubled = true)
    keywords(
        """begin break catch class continue data do dynamicparam else elseif end enum exit filter finally for foreach from function if in
        param process return switch throw trap try until using var while workflow""",
    )
    declares("function filter class", Entity)
    operators("=+*/%!|<>&", Keyword)
    innerNameChars = "-"
    calls = Entity
    custom = { readPowerShellVariable() || readPowerShellWord() }
}

private fun CodeLexer.readPowerShellVariable(): Boolean = with(scanner) {
    if (peek() != '$' || !peek(1).let { it.isLetter() || it in "_?^$" }) return false
    val from = pos++
    skipWhile { it.isLetterOrDigit() || it in "_:?^$" }
    if (text.substring(from, pos).lowercase() in setOf("\$true", "\$false", "\$null")) tokens.add(from, pos, Constant)
    true
}

/** `Get-Item`, `-eq`, and parameters such as `-Path` */
private fun CodeLexer.readPowerShellWord(): Boolean = with(scanner) {
    val isDashed = peek() == '-' && peek(1).isLetter()
    if (!isDashed && !peek().isLetter() || lastWord.lowercase() == "function") return false
    var index = pos + 1
    while (charAt(index).isLetterOrDigit() || charAt(index) == '-') index++
    val word = text.substring(pos, index)
    if (!isDashed && ('-' !in word || charAt(pos - 1) == '.')) return false
    takeTo(index, if (!isDashed) Constant else if (word.lowercase() in powerShellOperators) Keyword else null)
    true
}

/** Files where each line starts with a command, and may be continued with a backslash. */
internal val DockerfileGrammar = Grammar { scanner ->
    with(scanner) {
        var isContinued = false
        while (!isAtEnd) {
            pos = skipBlanks()
            val lineEnd = lineEnd()
            if (peek() == '#') {
                takeTo(lineEnd, TokenType.Comment)
            } else {
                if (!isContinued) readDockerInstruction()
                readDockerArguments(lineEnd)
                isContinued = charAt(lineEnd - 1) == '\\'
            }
            pos = lineEnd + 1
        }
    }
}

private fun Scanner.readDockerInstruction() {
    val from = pos
    skipWhile { it.isLetter() }
    val word = text.substring(from, pos).uppercase()
    tokens.add(from, pos, Keyword)
    if (word == "ONBUILD" || word == "HEALTHCHECK") {
        pos = skipBlanks()
        if (peek().isUpperCase()) readDockerInstruction()
    }
}

private fun Scanner.readDockerArguments(lineEnd: Int) {
    while (pos < lineEnd) {
        val char = peek()
        when {
            char == '"' || char == '\'' -> {
                val close = indexOf(char, pos + 1, lineEnd)
                if (close < lineEnd) takeTo(close + 1, TokenType.String) else pos++
            }
            char == '\\' -> pos += 2
            startsWith(" AS ", ignoreCase = true) -> {
                pos++
                take(2, Keyword)
            }
            else -> pos++
        }
    }
}

internal val MakefileGrammar = Grammar { scanner ->
    with(scanner) {
        while (!isAtEnd) {
            val lineEnd = logicalLineEnd()
            when (peek()) {
                '\t' -> {
                    skipWhile { it.isWhitespace() || it in "@-+" }
                    embed(ShellGrammar, lineEnd.coerceAtLeast(pos))
                }
                else -> readMakeLine(lineEnd)
            }
            pos = lineEnd(pos) + 1
        }
    }
}

/** The end of the line including those that it is continued on. */
private fun Scanner.logicalLineEnd(): Int {
    var lineEnd = lineEnd()
    while (lineEnd < end && charAt(lineEnd - 1) == '\\') lineEnd = lineEnd(lineEnd + 1)
    return lineEnd
}

private val makeKeywords = setOf(
    "ifeq", "ifneq", "ifdef", "ifndef", "else", "endif", "include", "-include", "sinclude", "define", "endef", "export", "unexport",
    "override",
    "vpath",
)

private fun Scanner.readMakeLine(lineEnd: Int) {
    pos = skipBlanks()
    val from = pos
    skipWhile { !it.isWhitespace() && it !in "=:(#" }
    if (text.substring(from, pos) in makeKeywords) tokens.add(from, pos, Keyword) else pos = from
    while (pos < lineEnd) {
        val char = peek()
        when {
            char == '#' -> return takeTo(lineEnd, TokenType.Comment)
            startsWith("$(") || startsWith("\${") -> {
                pos += 2
                val name = pos
                skipWhile { it.isLetterOrDigit() || it in "_-" }
                if (peek() == ' ') tokens.add(name, pos, Constant)
            }
            char == ':' && peek(1) != '=' && peek(1) != ':' -> {
                val target = text.substring(from, pos)
                if (tokens.size == 0 || tokens.end(tokens.size - 1) <= from) {
                    tokens.add(from, pos, if (target.startsWith('.')) Constant else Entity)
                }
                return takeTo(lineEnd, null)
            }
            char == '=' || char in ":+?!" && (peek(1) == '=' || peek(2) == '=') -> {
                takeTo(indexOf('=') + 1, Keyword)
                while (pos < lineEnd) if (charAt(pos) == '#') takeTo(lineEnd, TokenType.Comment) else pos++
            }
            else -> pos++
        }
    }
}

internal val CMakeGrammar = codeGrammar {
    ignoreCase = true
    blockComment("#[[", "]]")
    lineComment("#")
    strings("\"", multiline = true, interpolation = Interpolation("\${", '}'))
    keywords(
        """if elseif else endif foreach endforeach while endwhile function endfunction macro endmacro return break continue block endblock
        and or not strequal equal less greater matches defined version_less version_greater version_equal version_greater_equal exists
        target command""",
    )
    constantWords("true false on off yes no")
    spaceBeforeArguments = true
    calls = Constant
}

internal val VimGrammar = codeGrammar {
    strings("\"")
    strings("'", escape = null, doubled = true)
    keywords(
        """if else elseif endif for endfor while endwhile function endfunction func endfunc fun endfun return let unlet const call execute
        try catch finally endtry throw set setlocal setglobal autocmd au augroup command highlight hi syntax syn source runtime echo echom
        echomsg echoerr normal silent finish abort break continue in map nmap vmap imap xmap omap cmap tmap noremap nnoremap vnoremap
        inoremap
        xnoremap onoremap cnoremap tnoremap colorscheme filetype packadd Plug def enddef var vim9script import export""",
    )
    declares("function func fun def", Entity)
    operators("=+-*/.<>!~|&?", Keyword)
    innerNameChars = "#:"
    calls = Entity
    custom = { readVimComment() || readVimBang() }
}

/** A quote starts a comment at the start of a line, or if there is no second one. */
private fun CodeLexer.readVimComment(): Boolean = with(scanner) {
    if (peek() != '"' || !isFirstInLine() && nearLineEnd().let { indexOf('"', pos + 1, it) < it }) return false
    takeTo(lineEnd(), TokenType.Comment)
    true
}

/** `function! foo()` */
private fun CodeLexer.readVimBang(): Boolean = with(scanner) {
    if (!startsWith("function!") || !isFirstInLine()) return false
    take(9, Keyword)
    pos = skipBlanks()
    skipWhile { it != '(' && it != '\n' }
    tokens.add(skipBlanks(lineStartOf(pos) + 9), pos, Entity)
    true
}

private fun Scanner.lineStartOf(index: Int): Int = text.lastIndexOf('\n', index - 1) + 1
