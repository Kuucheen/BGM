package io.github.kuucheen.bettergithub.core.conversation.form

/** A value in a YAML document. */
sealed interface Yaml {
    /** Any single value. Null for `key:` without one. */
    data class Scalar(val value: String?) : Yaml

    data class Sequence(val values: List<Yaml>) : Yaml

    data class Mapping(val entries: Map<String, Yaml>) : Yaml

    operator fun get(key: String): Yaml? = (this as? Mapping)?.entries?.get(key)

    val text: String? get() = (this as? Scalar)?.value

    val isTrue: Boolean get() = text.equals("true", ignoreCase = true)

    /** The items of a list. A single value counts as a list with one item, as it does for GitHub. */
    val items: List<Yaml>
        get() = when (this) {
            is Sequence -> values
            is Mapping -> listOf(this)
            is Scalar -> if (value == null) emptyList() else listOf(this)
        }

    companion object {
        /**
         * Reads the part of YAML that people use in issue forms and front matter: nested lists and mappings, quoted and
         * multi-line text, `[a, b]` and comments. Throws [YamlException] for anything it can't make sense of.
         */
        fun parse(text: String): Yaml = YamlParser(text).parse()
    }
}

class YamlException(message: String) : Exception(message)

/**
 * Works through the document line by line. Everything that belongs to a value is indented further than its parent,
 * so each function takes the indentation of the parent and stops at the first line that isn't deeper.
 */
private class YamlParser(text: String) {
    private val lines = text.removePrefix("\uFEFF").replace("\r\n", "\n").split('\n').toMutableList()
    private var index = 0

    fun parse(): Yaml {
        skipBlankLines()
        if (index < lines.size && lines[index].startsWith("---")) index++
        val value = parseBlock(parentIndent = -1)
        skipBlankLines()
        if (index < lines.size && !lines[index].startsWith("...") && !lines[index].startsWith("---")) fail("Unexpected indentation")
        return value
    }

    private fun parseBlock(parentIndent: Int): Yaml {
        skipBlankLines()
        if (index >= lines.size) return Yaml.Scalar(null)
        val indent = indentOf(lines[index])
        if (indent <= parentIndent) return Yaml.Scalar(null)
        val content = lines[index].substring(indent)
        return when {
            content.isSequenceItem() -> parseSequence(indent)
            keyOf(content) != null -> parseMapping(indent)
            else -> {
                index++
                parseValue(content, parentIndent)
            }
        }
    }

    private fun parseSequence(indent: Int): Yaml {
        val items = mutableListOf<Yaml>()
        while (nextLineIs(indent) { it.isSequenceItem() }) {
            // `- key: value` is the same as `key: value` one step further in.
            lines[index] = lines[index].replaceRange(indent, indent + 1, " ")
            items += if (lines[index].isBlankOrComment()) {
                index++
                parseBlock(indent)
            } else {
                parseBlock(indent)
            }
        }
        return Yaml.Sequence(items)
    }

    private fun parseMapping(indent: Int): Yaml {
        val entries = linkedMapOf<String, Yaml>()
        while (nextLineIs(indent) { !it.isSequenceItem() }) {
            val content = lines[index].substring(indent)
            val key = keyOf(content) ?: fail("Expected a key")
            index++
            entries[key.name] = if (key.rest.isBlankOrComment()) parseNestedValue(indent) else parseValue(key.rest.trimStart(), indent)
        }
        return Yaml.Mapping(entries)
    }

    /** The value below a `key:`. Lists may start in the same column as the key. */
    private fun parseNestedValue(indent: Int): Yaml =
        if (nextLineIs(indent) { it.isSequenceItem() }) parseSequence(indent) else parseBlock(indent)

    /** A value that starts with [first] in the line before [index]. */
    private fun parseValue(first: String, parentIndent: Int): Yaml = when (first[0]) {
        '|', '>' -> Yaml.Scalar(parseBlockScalar(first, parentIndent))
        '"', '\'', '[', '{' -> parseFlowLines(first)
        else -> Yaml.Scalar(parsePlainText(first, parentIndent))
    }

    private fun parsePlainText(first: String, parentIndent: Int): String? {
        val parts = mutableListOf(first.withoutComment())
        // Text can go on in the next line, unless a comment ended it.
        val canContinue = first.withoutComment() == first.trimEnd()
        while (canContinue && index < lines.size && !lines[index].isBlankOrComment() && indentOf(lines[index]) > parentIndent) {
            if (keyOf(lines[index].trim()) != null) fail("Unexpected key")
            parts += lines[index++].trim().withoutComment()
        }
        return parts.joinToString(" ").takeUnless { it.isEmpty() || it == "~" || it == "null" }
    }

    private fun parseBlockScalar(header: String, parentIndent: Int): String {
        val explicitIndent = header.firstOrNull { it.isDigit() }?.digitToInt()
        val content = mutableListOf<String>()
        while (index < lines.size && (lines[index].isBlank() || indentOf(lines[index]) > parentIndent)) content += lines[index++]
        val indent = explicitIndent?.let { maxOf(parentIndent, 0) + it } ?: content.firstOrNull { it.isNotBlank() }?.let(::indentOf) ?: 0
        val trailingBlankLines = content.takeLastWhile { it.isBlank() }.size
        val body = content.dropLast(trailingBlankLines).map { it.drop(indent) }
        val text = if (header[0] == '|') body.joinToString("\n") else fold(body)
        return text + when {
            '-' in header.withoutComment() || body.isEmpty() -> ""
            '+' in header.withoutComment() -> "\n".repeat(trailingBlankLines)
            else -> "\n"
        }
    }

    /** Joins lines with spaces as `>` does. Empty lines and indented ones keep their line breaks. */
    private fun fold(lines: List<String>): String = buildString {
        lines.forEachIndexed { position, line ->
            val previous = lines.getOrNull(position - 1)
            when {
                previous == null -> Unit
                line.isEmpty() -> append('\n')
                previous.isEmpty() -> if (line.startsWith(' ')) append('\n')
                line.startsWith(' ') || previous.startsWith(' ') -> append('\n')
                else -> append(' ')
            }
            append(line)
        }
    }

    /** Quoted text, `[a, b]` and `{a: b}`, which may continue on the following lines whatever their indentation. */
    private fun parseFlowLines(first: String): Yaml {
        var text = first
        while (true) {
            val reader = FlowReader(text)
            val value = reader.read()
            if (value != null) {
                if (!reader.rest().isBlankOrComment()) fail("Unexpected text after a value")
                return value
            }
            if (index >= lines.size) fail("A quote or bracket is never closed")
            text += "\n" + lines[index++].trim()
        }
    }

    private fun nextLineIs(indent: Int, matches: (String) -> Boolean): Boolean {
        skipBlankLines()
        if (index >= lines.size || lines[index].startsWith("...") || lines[index].startsWith("---")) return false
        return indentOf(lines[index]) == indent && matches(lines[index].substring(indent))
    }

    private fun skipBlankLines() {
        while (index < lines.size && lines[index].isBlankOrComment()) index++
    }

    private fun indentOf(line: String) = line.length - line.trimStart(' ').length

    private fun fail(reason: String): Nothing = throw YamlException("$reason in line ${index + 1}")
}

private class Key(val name: String, val rest: String)

/** Splits `key: value`. Returns null for text that isn't an entry of a mapping. */
private fun keyOf(content: String): Key? {
    if (content[0] == '"' || content[0] == '\'') {
        val reader = FlowReader(content)
        val name = reader.read()?.text ?: return null
        val rest = reader.rest().trimStart()
        return if (rest.startsWith(':')) Key(name, rest.drop(1)) else null
    }
    if (content[0] in "[{|>#") return null
    var colon = content.indexOf(':')
    while (colon >= 0 && colon != content.lastIndex && content[colon + 1] !in " \t") colon = content.indexOf(':', colon + 1)
    if (colon <= 0 || " #" in content.take(colon)) return null
    return Key(content.take(colon).trimEnd(), content.drop(colon + 1))
}

private fun String.isSequenceItem() = this == "-" || startsWith("- ")

private fun String.isBlankOrComment() = isBlank() || trimStart().startsWith('#')

/** Cuts off a comment, which has to be separated by a space: `C#` is not one. */
private fun String.withoutComment(): String = substringBefore(" #").trimEnd()

/** Reads values that have their own delimiters. [read] returns null when the text ends too early. */
private class FlowReader(private val text: String) {
    private var position = 0

    fun rest(): String = text.substring(position)

    fun read(): Yaml? {
        skipSpace()
        return when (text.getOrNull(position)) {
            null -> null
            '"' -> readDoubleQuoted()?.let { Yaml.Scalar(it) }
            '\'' -> readSingleQuoted()?.let { Yaml.Scalar(it) }
            '[' -> readList()
            '{' -> readMap()
            else -> readPlain()
        }
    }

    private fun readList(): Yaml? {
        val items = mutableListOf<Yaml>()
        position++
        while (true) {
            skipSpace()
            when (text.getOrNull(position) ?: return null) {
                ']' -> {
                    position++
                    return Yaml.Sequence(items)
                }
                ',' -> position++
                else -> items += read() ?: return null
            }
        }
    }

    private fun readMap(): Yaml? {
        val entries = linkedMapOf<String, Yaml>()
        position++
        while (true) {
            skipSpace()
            when (text.getOrNull(position) ?: return null) {
                '}' -> {
                    position++
                    return Yaml.Mapping(entries)
                }
                ',' -> position++
                else -> {
                    val key = read()?.text ?: return null
                    skipSpace()
                    if (text.getOrNull(position) == ':') {
                        position++
                        entries[key] = read() ?: return null
                    } else {
                        entries[key] = Yaml.Scalar(null)
                    }
                }
            }
        }
    }

    private fun readPlain(): Yaml {
        val start = position
        while (position < text.length && text[position] !in ",]}\n" && !isKeyEnd()) position++
        return Yaml.Scalar(text.substring(start, position).trim())
    }

    private fun isKeyEnd() = text[position] == ':' && (position == text.lastIndex || text[position + 1] in " \n")

    private fun readSingleQuoted(): String? {
        val result = StringBuilder()
        position++
        while (position < text.length) {
            val char = text[position++]
            when {
                char != '\'' -> result.append(char)
                text.getOrNull(position) == '\'' -> {
                    result.append('\'')
                    position++
                }
                else -> return result.toString().foldLines()
            }
        }
        return null
    }

    private fun readDoubleQuoted(): String? {
        val end = findClosingQuote() ?: return null
        val raw = text.substring(position + 1, end).foldLines()
        position = end + 1
        return raw.unescape()
    }

    private fun findClosingQuote(): Int? {
        var at = position + 1
        while (at < text.length) {
            when (text[at]) {
                '\\' -> at += 2
                '"' -> return at
                else -> at++
            }
        }
        return null
    }

    private fun String.unescape(): String = ESCAPE.replace(this) { match ->
        val code = match.groupValues[1]
        when (code[0]) {
            'n' -> "\n"
            't' -> "\t"
            'r' -> "\r"
            '0' -> "\u0000"
            'x', 'u', 'U' -> code.drop(1).toInt(16).toText()
            else -> code
        }
    }

    private fun Int.toText(): String =
        if (this < 0x10000) {
            toChar().toString()
        } else {
            charArrayOf((0xD7C0 + (this shr 10)).toChar(), (0xDC00 + (this and 0x3FF)).toChar()).concatToString()
        }

    /** Line breaks within quotes count as spaces, and empty lines as line breaks. */
    private fun String.foldLines(): String = replace(LINE_BREAKS) { if (it.value.length == 1) " " else it.value.drop(1) }

    private fun skipSpace() {
        while (position < text.length && text[position].isWhitespace()) position++
    }

    private companion object {
        val ESCAPE = Regex("""\\(x[0-9a-fA-F]{2}|u[0-9a-fA-F]{4}|U[0-9a-fA-F]{8}|[^xuU])""")
        val LINE_BREAKS = Regex("\n+")
    }
}
