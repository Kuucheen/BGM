package io.github.kuucheen.bettergithub.feature.actions.workflow

import kotlinx.coroutines.flow.mapNotNull

/** A value of a YAML file. */
sealed interface Yaml {
    data class Mapping(val entries: Map<String, Yaml>) : Yaml
    data class Sequence(val items: List<Yaml>) : Yaml

    /** Any single value. Missing values are empty. */
    data class Scalar(val text: String) : Yaml
}

operator fun Yaml?.get(key: String): Yaml? = (this as? Yaml.Mapping)?.entries?.get(key)

/** The text of a single value, or null for lists, mappings and missing values. */
val Yaml?.text: String? get() = (this as? Yaml.Scalar)?.text?.ifEmpty { null }

/** The texts of a list. A single value counts as a list with one entry, as it does in workflow files. */
val Yaml?.texts: List<String> get() = if (this is Yaml.Sequence) items.mapNotNull { it.text } else listOfNotNull(text)

/**
 * Reads the part of YAML that workflow files use: nested mappings and lists, plain, quoted and block texts, flow style
 * (`[a, b]`), comments and anchors. Never fails; lines that make no sense are skipped.
 */
fun parseYaml(text: String): Yaml = YamlParser(text).parse()

private const val MAX_DEPTH = 100

private class YamlParser(text: String) {
    private val lines = text.removePrefix("\uFEFF").lines().toMutableList()
    private val anchors = mutableMapOf<String, Yaml>()
    private var depth = 0
    private var position = 0

    fun parse(): Yaml = block(0)

    /** Reads what comes next, if it is indented by at least [minIndent]. */
    private fun block(minIndent: Int): Yaml {
        // Nobody nests this deep, except to crash programs that read it.
        if (depth >= MAX_DEPTH) return EMPTY
        depth++
        return content(minIndent).also { depth-- }
    }

    private fun content(minIndent: Int): Yaml {
        val line = nextLine() ?: return EMPTY
        val indent = line.indent()
        if (indent < minIndent) return EMPTY
        val content = line.trim()
        return when {
            content.isListItem() -> sequence(indent)
            keyLength(content) != null -> mapping(indent)
            else -> {
                position++
                value(content, indent - 1)
            }
        }
    }

    private fun sequence(indent: Int): Yaml {
        val items = mutableListOf<Yaml>()
        while (true) {
            val line = nextLine() ?: break
            if (line.indent() != indent || !line.trim().isListItem()) break
            // Without the dash, the rest of the line looks like any other nested block.
            lines[position] = " ".repeat(indent + 1) + line.substring(indent + 1)
            val rest = lines[position].trim()
            items += if (withoutComment(rest).isEmpty() || keyLength(rest) != null || rest.isListItem()) {
                block(indent + 1)
            } else {
                position++
                value(rest, indent)
            }
        }
        return Yaml.Sequence(items)
    }

    private fun mapping(indent: Int): Yaml {
        val entries = LinkedHashMap<String, Yaml>()
        while (true) {
            val line = nextLine() ?: break
            if (line.indent() < indent || line.trim().isListItem()) break
            position++
            val content = line.trim()
            val length = keyLength(content)
            if (line.indent() > indent || length == null) continue
            entries[unquote(content.take(length).trim())] = value(content.drop(length + 1).trim(), indent, isMappingValue = true)
        }
        return Yaml.Mapping(entries)
    }

    /** Reads a value that starts with [first] and may continue on the following lines, if they are indented by more than [indent]. */
    private fun value(first: String, indent: Int, isMappingValue: Boolean = false): Yaml = when {
        first.startsWith('&') -> {
            val name = first.drop(1).substringBefore(' ')
            val named = first.drop(1 + name.length).trim()
            // Nothing can have two names.
            if (named.startsWith('&')) EMPTY else value(named, indent, isMappingValue).also { anchors[name] = it }
        }
        first.startsWith('*') -> anchors[withoutComment(first).drop(1).trim()] ?: EMPTY
        first.startsWith('!') -> value(first.withoutTags(), indent, isMappingValue)
        withoutComment(first).isEmpty() -> nested(indent, isMappingValue)
        first.startsWith('|') || first.startsWith('>') -> blockText(first, indent)
        first.startsWith('[') || first.startsWith('{') -> FlowReader(continued(first, indent) { isBalanced(it) }).read()
        first.startsWith('"') || first.startsWith('\'') -> {
            val text = continued(first, indent) { closingQuote(it, 0) != null }
            Yaml.Scalar(unquote(text.take((closingQuote(text, 0) ?: text.lastIndex) + 1)))
        }
        else -> plainText(first, indent)
    }

    private fun nested(indent: Int, isMappingValue: Boolean): Yaml {
        val next = nextLine() ?: return EMPTY
        // Lists below a key are often not indented any further than the key.
        val sameLevelList = isMappingValue && next.indent() == indent && next.trim().isListItem()
        return block(if (sameLevelList) indent else indent + 1)
    }

    private fun plainText(first: String, indent: Int): Yaml {
        val text = StringBuilder(withoutComment(first))
        while (true) {
            val line = nextLine() ?: break
            if (line.indent() <= indent) break
            text.append(' ').append(withoutComment(line.trim()))
            position++
        }
        return Yaml.Scalar(text.toString().takeUnless { it == "~" || it == "null" }.orEmpty())
    }

    /** `|` keeps line breaks, `>` joins lines that belong together. */
    private fun blockText(header: String, indent: Int): Yaml {
        val explicit = header.firstOrNull { it in '1'..'9' }?.digitToInt()
        val collected = mutableListOf<String>()
        var contentIndent = explicit?.let { indent.coerceAtLeast(0) + it }
        while (position < lines.size) {
            val line = lines[position]
            if (line.isNotBlank()) {
                if (line.indent() < (contentIndent ?: (indent + 1))) break
                if (contentIndent == null) contentIndent = line.indent()
            }
            collected += line.drop(contentIndent ?: line.length)
            position++
        }
        val content = collected.dropLastWhile { it.isBlank() }
        val text = if (header.startsWith('|')) content.joinToString("\n") else fold(content)
        return Yaml.Scalar(if ('-' in header.take(3) || text.isEmpty()) text else text + "\n")
    }

    private fun fold(content: List<String>): String = buildString {
        content.forEachIndexed { index, line ->
            when {
                line.isBlank() -> append('\n')
                index > 0 && content[index - 1].isNotBlank() -> append(' ').append(line)
                else -> append(line)
            }
        }
    }

    /** Appends lines to [first] until it [isComplete]. */
    private fun continued(first: String, indent: Int, isComplete: (String) -> Boolean): String {
        var text = first
        while (!isComplete(text) && position < lines.size) {
            val line = lines[position]
            if (line.isNotBlank() && line.indent() <= indent && !line.trim().startsWithClosing()) break
            text = withoutComment(text) + " " + line.trim()
            position++
        }
        return text
    }

    /** The next line with content, skipping empty lines, comments and document markers. */
    private fun nextLine(): String? {
        while (position < lines.size) {
            val line = lines[position]
            val content = line.trim()
            if (content.isNotEmpty() && !content.startsWith('#') && line != "---" && line != "...") return line
            position++
        }
        return null
    }

    companion object {
        val EMPTY = Yaml.Scalar("")
    }
}

/** Reads lists and mappings in brackets from a single line. */
private class FlowReader(private val text: String) {
    private var index = 0
    private var depth = 0

    fun read(): Yaml {
        skipSpace()
        if (depth >= MAX_DEPTH) return YamlParser.EMPTY
        depth++
        return when (text.getOrNull(index)) {
            '[' -> Yaml.Sequence(items(']') { read() })
            '{' -> Yaml.Mapping(items('}') { entry() }.toMap())
            else -> Yaml.Scalar(scalar())
        }.also { depth-- }
    }

    private fun <T> items(closing: Char, readItem: () -> T): List<T> {
        val items = mutableListOf<T>()
        index++
        while (true) {
            skipSpace()
            when (text.getOrNull(index)) {
                null -> return items
                closing -> {
                    index++
                    return items
                }
                ',' -> index++
                else -> {
                    val before = index
                    items += readItem()
                    if (index == before) index++
                }
            }
        }
    }

    private fun entry(): Pair<String, Yaml> {
        val key = scalar(isKey = true)
        skipSpace()
        if (text.getOrNull(index) != ':') return key to YamlParser.EMPTY
        index++
        return key to read()
    }

    private fun scalar(isKey: Boolean = false): String {
        skipSpace()
        val start = index
        closingQuote(text, start)?.let { end ->
            index = end + 1
            return unquote(text.substring(start, index))
        }
        while (index < text.length && text[index] !in ",]}[{" && !(isKey && text[index] == ':')) index++
        return text.substring(start, index).trim()
    }

    private fun skipSpace() {
        while (index < text.length && text[index] == ' ') index++
    }
}

private fun String.indent(): Int = indexOfFirst { it != ' ' }.let { if (it < 0) length else it }

/** Removes types such as `!!str`, which don't matter here. */
private fun String.withoutTags(): String {
    var rest = this
    while (rest.startsWith('!')) rest = rest.substringAfter(' ', "").trim()
    return rest
}

private fun String.isListItem(): Boolean = this == "-" || startsWith("- ")

private fun String.startsWithClosing(): Boolean = startsWith(']') || startsWith('}')

/** Position of the colon behind the key that [content] starts with, or null if it isn't an entry of a mapping. */
private fun keyLength(content: String): Int? {
    if (content.isEmpty() || content[0] in "[{#|>&*") return null
    val from = if (content[0] == '"' || content[0] == '\'') (closingQuote(content, 0) ?: return null) + 1 else 0
    for (index in from until content.length) {
        if (content[index] == ':' && (index + 1 == content.length || content[index + 1] == ' ')) return index
        if (from > 0 && content[index] != ' ') return null
        if (content[index] == '#' && index > 0 && content[index - 1] == ' ') return null
    }
    return null
}

/** Index of the quote that ends the text starting at [start], or null if there is none or it isn't quoted. */
private fun closingQuote(text: String, start: Int): Int? {
    val quote = text.getOrNull(start)?.takeIf { it == '"' || it == '\'' } ?: return null
    var index = start + 1
    while (index < text.length) {
        when {
            quote == '"' && text[index] == '\\' -> index++
            text[index] == quote && quote == '\'' && text.getOrNull(index + 1) == quote -> index++
            text[index] == quote -> return index
        }
        index++
    }
    return null
}

/** Cuts off a comment, which has to be separated by a space and can't be inside of quotes. */
private fun withoutComment(text: String): String {
    var index = 0
    while (index < text.length) {
        val isWordStart = index == 0 || text[index - 1] in " [{,:"
        if (text[index] == '#' && (index == 0 || text[index - 1] == ' ')) return text.take(index).trim()
        index = (if (isWordStart) closingQuote(text, index) else null) ?: index
        index++
    }
    return text.trim()
}

private fun isBalanced(text: String): Boolean {
    var depth = 0
    var index = 0
    while (index < text.length) {
        when (text[index]) {
            '[', '{' -> depth++
            ']', '}' -> if (--depth == 0) return true
            '"', '\'' -> index = closingQuote(text, index) ?: index
        }
        index++
    }
    return false
}

private fun unquote(text: String): String = when {
    text.length < 2 -> text
    text.startsWith('\'') && text.endsWith('\'') -> text.substring(1, text.lastIndex).replace("''", "'")
    text.startsWith('"') && text.endsWith('"') -> unescape(text.substring(1, text.lastIndex))
    else -> text
}

private fun unescape(text: String): String {
    if ('\\' !in text) return text
    return buildString {
        var index = 0
        while (index < text.length) {
            val char = text[index++]
            if (char != '\\' || index == text.length) {
                append(char)
                continue
            }
            when (val code = text[index++]) {
                'n' -> append('\n')
                't' -> append('\t')
                'r' -> append('\r')
                'u' -> {
                    text.drop(index).take(4).toIntOrNull(16)?.let { append(it.toChar()) }
                    index += 4
                }
                else -> append(code)
            }
        }
    }
}
