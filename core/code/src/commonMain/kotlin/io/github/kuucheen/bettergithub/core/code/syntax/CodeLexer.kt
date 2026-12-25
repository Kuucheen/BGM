package io.github.kuucheen.bettergithub.core.code.syntax

/** Finds the tokens of programming languages that are described by a [CodeSyntax]. */
internal class CodeLexer(val syntax: CodeSyntax, val scanner: Scanner) {
    private val brackets = ArrayList<Char>()
    private var pendingDeclaration: Declaration? = null

    /** How many pieces of code inside other code are being read right now. */
    private var nesting = 0

    /** False when so many pieces of code contain each other that it can't be real code. */
    val canNest: Boolean get() = nesting < MAX_NESTING

    /** Whether a value may start here. That tells regular expressions from divisions, and JSX from comparisons. */
    var expressionExpected = true

    /** The type of the last keyword-like word, for languages where the meaning of a name depends on it. */
    var lastWord: String = ""
        private set

    /** Reads until the end, or until the bracket [closing] that belongs to an opening one before the start. */
    fun run(closing: Char? = null) {
        val base = brackets.size
        while (!scanner.isAtEnd) {
            val char = scanner.peek()
            if (char == closing && brackets.size == base) break
            step(char, base)
        }
        while (brackets.size > base) brackets.removeAt(brackets.lastIndex)
    }

    /** Reads an expression inside something else, up to the bracket [closing]. */
    fun readNested(closing: Char) {
        nesting++
        expressionExpected = true
        run(closing)
        nesting--
    }

    /** Reads code up to [target]. */
    fun runTo(target: Int) {
        val part = CodeLexer(syntax, Scanner(scanner.text, scanner.pos, target.coerceAtMost(scanner.end), scanner.tokens))
        part.expressionExpected = expressionExpected
        part.nesting = nesting + 1
        part.run()
        scanner.pos = part.scanner.pos
    }

    /** The end of the name at the current position, or the position itself if there is none. */
    fun nameEnd(): Int {
        var index = scanner.pos
        if (!syntax.startsName(scanner.peek())) return index
        while (syntax.continuesName(scanner.charAt(index))) index++
        return index
    }

    private fun step(char: Char, base: Int) {
        when {
            char.isWhitespace() -> scanner.pos++
            syntax.custom?.invoke(this) == true -> Unit
            readRule(char) -> Unit
            syntax.startsName(char) -> readName()
            char.isDigit() || char == '.' && scanner.peek(1).isDigit() && !scanner.charAt(scanner.pos - 1).isLetterOrDigit() -> readNumber()
            char == '/' && syntax.regexLiterals && expressionExpected && readRegex() -> Unit
            syntax.isOperator(char) -> readOperator()
            else -> readPunctuation(char, base)
        }
    }

    private fun readRule(char: Char): Boolean {
        val rules = syntax.rulesFor(char) ?: return false
        return rules.any { scanner.startsWith(it.open) && it.read(this) }
    }

    private fun readName() = with(scanner) {
        val from = pos
        skipWhile(syntax::continuesName)
        val word = text.substring(from, pos)
        val isMember = isMember(from)
        val known = if (isMember) null else syntax.word(word)
        val type = if (known != null && !(known != TokenType.Keyword && pendingDeclaration != null)) known else nameType(word, isMember)
        if (type != null) tokens.add(from, pos, type)
        expressionExpected = known == TokenType.Keyword
        lastWord = word
        if (!isMember) syntax.declaration(word)?.let(::startDeclaration)
    }

    private fun isMember(from: Int): Boolean = when (scanner.charAt(from - 1)) {
        '.' -> scanner.charAt(from - 2) != '.'
        '>' -> syntax.arrowMembers && scanner.charAt(from - 2) == '-'
        ':' -> syntax.arrowMembers && scanner.charAt(from - 2) == ':'
        else -> false
    }

    private fun startDeclaration(declaration: Declaration) {
        val next = scanner.skipBlanks()
        val char = scanner.charAt(next)
        if (declaration.isPath && syntax.startsName(char)) {
            scanner.pos = next
            scanner.skipWhile { syntax.continuesName(it) || it in ".\\:" }
            declaration.type?.let { scanner.tokens.add(next, scanner.pos, it) }
            return
        }
        val named = syntax.startsName(char) || declaration.isFunction && (char == '<' || char == '(' && next > scanner.pos)
        pendingDeclaration = declaration.takeIf { named }
    }

    private fun nameType(word: String, isMember: Boolean): TokenType? {
        val next = scanner.charAt(if (syntax.spaceBeforeArguments) scanner.skipBlanks() else scanner.pos)
        val isCall = next == '('
        pendingDeclaration?.let {
            if (!it.isFunction || isCall || next == '<') {
                pendingDeclaration = null
                return it.type
            }
        }
        val isCapitalized = word[0].isUpperCase()
        return when {
            isCall && isCapitalized && syntax.constructorCalls != null -> syntax.constructorCalls
            isCall && isMember && syntax.methodCalls != null -> syntax.methodCalls
            isCall && syntax.calls != null -> syntax.calls
            isMember && syntax.members != null -> syntax.members
            syntax.keys != null && scanner.peek() == ':' && scanner.peek(1) != ':' && brackets.lastOrNull() == '{' -> syntax.keys
            isCapitalized && syntax.constants != null && word.isConstantName() -> syntax.constants
            isCapitalized -> syntax.capitalized
            else -> null
        }
    }

    private fun String.isConstantName() = length > 1 && all { it.isUpperCase() || it.isDigit() || it == '_' }

    private fun readNumber() = with(scanner) {
        val from = pos
        val isHex = text[pos] == '0' && peek(1).lowercaseChar() in "xbo"
        while (!isAtEnd) {
            val char = text[pos]
            val continues = char.isLetterOrDigit() || char == '_' ||
                char == '.' && peek(1).isDigit() ||
                char == syntax.digitSeparator && peek(1).isLetterOrDigit() ||
                !isHex && char in "+-" && text[pos - 1] in "eE" && peek(1).isDigit()
            if (!continues) break
            pos++
        }
        tokens.add(from, pos, TokenType.Constant)
        expressionExpected = false
    }

    private fun readRegex(): Boolean = with(scanner) {
        var index = pos + 1
        var inClass = false
        val limit = nearLineEnd()
        while (index < limit) {
            when (text[index]) {
                '\\' -> index++
                '[' -> inClass = true
                ']' -> inClass = false
                '/' -> if (!inClass) {
                    index++
                    while (charAt(index).isLetter()) index++
                    takeTo(index, TokenType.String)
                    expressionExpected = false
                    return true
                }
            }
            index++
        }
        false
    }

    private fun readOperator() = with(scanner) {
        val from = pos
        do pos++ while (!isAtEnd && syntax.isOperator(text[pos]) && syntax.rulesFor(text[pos])?.any { startsWith(it.open) } != true)
        tokens.add(from, pos, syntax.operatorType!!)
        expressionExpected = true
    }

    private fun readPunctuation(char: Char, base: Int) {
        when (char) {
            '(', '[', '{' -> brackets += char
            ')', ']', '}' -> if (brackets.size > base) brackets.removeAt(brackets.lastIndex)
        }
        if (char == '{' || char == ';' || char == '=') pendingDeclaration = null
        expressionExpected = char !in ")]}"
        scanner.pos++
    }

    fun startsInterpolation(interpolation: Interpolation): Boolean = with(scanner) {
        val variable = interpolation.variable
        startsWith(interpolation.open) && canNest ||
            variable != null && startsWith(variable) && peek(variable.length).let { it.isLetter() || it == '_' }
    }

    /** Reads `${foo}` or `$foo`. */
    fun readInterpolation(interpolation: Interpolation) = with(scanner) {
        if (startsWith(interpolation.open)) {
            take(interpolation.open.length, interpolation.type)
            readNested(interpolation.close)
            if (!isAtEnd) take(1, interpolation.type)
        } else {
            val from = pos
            pos += interpolation.variable!!.length
            skipWhile { it.isLetterOrDigit() || it == '_' }
            if (interpolation.type != null) tokens.add(from, pos, interpolation.type)
        }
    }

    /** Reads text with interpolations up to [target]. */
    fun readText(target: Int, interpolation: Interpolation, type: TokenType = TokenType.String) = with(scanner) {
        var from = pos
        while (pos < target) {
            if (startsInterpolation(interpolation)) {
                tokens.add(from, pos, type)
                readInterpolation(interpolation)
                from = pos
            } else {
                pos++
            }
        }
        tokens.add(from, pos, type)
    }

    private companion object {
        const val MAX_NESTING = 24
    }
}
