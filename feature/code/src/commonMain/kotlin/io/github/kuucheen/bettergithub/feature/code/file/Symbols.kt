package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SymbolKind { Type, Function, Value, Heading }

/** Something defined in a file. [depth] is how deeply it is nested. */
@Immutable
data class CodeSymbol(val name: String, val kind: SymbolKind, val line: Int, val depth: Int)

/** Finds a definition in one line. The first group is the indentation, the second the name. */
private class SymbolRule(val kind: SymbolKind, pattern: String) {
    val regex = Regex(pattern)
}

private fun type(pattern: String) = SymbolRule(SymbolKind.Type, pattern)
private fun function(pattern: String) = SymbolRule(SymbolKind.Function, pattern)
private fun value(pattern: String) = SymbolRule(SymbolKind.Value, pattern)

private const val JAVA_MODIFIERS = "(?:public|private|protected|internal|static|final|abstract|sealed|partial|async|override|" +
    "virtual|default|synchronized|readonly|record|unsafe|extern|new)"

private val kotlin = listOf(
    type("^(\\s*)(?:[a-z]+ )*(?:class|interface|object|typealias) +(\\w+)"),
    function("^(\\s*)(?:[a-z]+ )*fun +(?:<[^>]*> *)?(?:[\\w.<>?*, ]+\\.)?(\\w+|`[^`]+`) *\\("),
    value(
        "^(|    )(?:(?:private|internal|public|protected|override|const|lateinit|abstract|open) )*" +
            "va[lr] +(?:<[^>]*> *)?(?:[\\w.<>?]+\\.)?(\\w+)",
    ),
)
private val java = listOf(
    type("^(\\s*)(?:[\\w-]+ )*(?:class|interface|enum|record|struct|@interface) +(\\w+)"),
    function("^(\\s+)(?:$JAVA_MODIFIERS +)+(?:<[^>]*> *)?(?:[\\w.<>\\[\\]?, ]+ +)?(\\w+) *\\([^;]*$"),
)
private val script = listOf(
    type("^(\\s*)(?:export +)?(?:default +)?(?:declare +)?(?:abstract +)?(?:class|interface|enum|type|namespace) +([\\w$]+)"),
    function("^(\\s*)(?:export +)?(?:default +)?(?:async +)?function\\*? +([\\w$]+)"),
    function("^(\\s*)(?:export +)?(?:const|let|var) +([\\w$]+)[^=]*= *(?:async *)?(?:\\([^)]*\\)|[\\w$]+)(?: *:[^=]+)? *=>"),
    function(
        "^(\\s+)(?:(?:public|private|protected|static|async|override|readonly|get|set) +)*" +
            "(?!if\\b|for\\b|while\\b|switch\\b|catch\\b|return\\b|function\\b)" +
            "([\\w$#]+) *\\([^)]*\\)(?: *:[^{]+)? *\\{$",
    ),
    value("^(|export +)(?:const|let|var) +([\\w$]+)"),
)
private val python = listOf(
    type("^(\\s*)class +(\\w+)"),
    function("^(\\s*)(?:async +)?def +(\\w+)"),
    value("^()([A-Z][A-Z0-9_]+) *(?::[^=]+)?="),
)
private val go = listOf(
    type("^()type +(\\w+)"),
    function("^()func +(?:\\([^)]*\\) *)?(\\w+)"),
    value("^()(?:var|const) +(\\w+)"),
)
private val rust = listOf(
    type("^(\\s*)(?:pub(?:\\([^)]*\\))? +)?(?:unsafe +)?(?:struct|enum|trait|union|mod|type) +(\\w+)"),
    type("^(\\s*)(impl\\b[^{]*[^{ ])"),
    function("^(\\s*)(?:pub(?:\\([^)]*\\))? +)?(?:(?:const|async|unsafe|extern(?: +\"[^\"]*\")?) +)*fn +(\\w+)"),
    function("^(\\s*)macro_rules! +(\\w+)"),
    value("^()(?:pub(?:\\([^)]*\\))? +)?(?:const|static) +(\\w+)"),
)
private val c = listOf(
    type("^(\\s*)(?:typedef +)?(?:class|struct|enum(?: +class)?|union|namespace) +(\\w+)[^;]*$"),
    function("^()(?!return\\b|else\\b|typedef\\b|#)(?:[\\w:<>,~]+[ *&]+)+([\\w:~]+) *\\([^;]*$"),
    value("^()# *define +(\\w+)"),
)
private val ruby = listOf(
    type("^(\\s*)(?:class|module) +([\\w:]+)"),
    function("^(\\s*)def +([\\w.?!=]+)"),
)
private val php = listOf(
    type("^(\\s*)(?:(?:abstract|final|readonly) +)*(?:class|interface|trait|enum) +(\\w+)"),
    function("^(\\s*)(?:(?:public|private|protected|static|abstract|final) +)*function +&?(\\w+)"),
)
private val swift = listOf(
    type("^(\\s*)(?:[\\w@()]+ +)*(?:class|struct|enum|protocol|extension|actor) +(?!func\\b|var\\b)([\\w.]+)"),
    function("^(\\s*)(?:[\\w@()]+ +)*func +([^ (<]+)"),
    function("^(\\s*)(?:[\\w@()]+ +)*(init)[?!]?\\("),
)
private val shell = listOf(function("^(\\s*)(?:function +)?([\\w:-]+) *\\(\\)"), function("^(\\s*)function +([\\w:-]+)"))

private val rules: Map<String, List<SymbolRule>> = buildMap {
    fun register(extensions: String, rules: List<SymbolRule>) = extensions.split(' ').forEach { put(it, rules) }
    register("kt kts gradle", kotlin)
    register("java cs scala", java)
    register("js jsx mjs cjs ts tsx mts cts vue svelte", script)
    register("py pyi", python)
    register("go", go)
    register("rs", rust)
    register("c h cc cpp cxx hpp hh m mm", c)
    register("rb rake gemspec", ruby)
    register("php", php)
    register("swift", swift)
    register("sh bash zsh", shell)
}

/** Searching longer lines takes long, and nobody writes definitions like that. */
private const val LONGEST_LINE = 400

private val heading = Regex("^(#{1,6}) +(.+?)[ #]*$")

/** Like [findSymbols], but in the background. Empty until then. */
@Composable
fun rememberSymbols(code: String?, fileName: String): List<CodeSymbol> {
    val symbols by produceState(emptyList<CodeSymbol>(), code, fileName) {
        value = withContext(Dispatchers.Default) { findSymbols(code.orEmpty(), fileName) }
    }
    return symbols
}

/** What a file defines, in order. Empty for languages the app doesn't know. */
fun findSymbols(code: String, fileName: String): List<CodeSymbol> {
    val extension = fileExtension(fileName)
    if (extension == "md" || extension == "markdown") return findHeadings(code)
    val rules = rules[extension] ?: return emptyList()
    val outer = ArrayDeque<Int>()
    return code.lineSequence().mapIndexedNotNull { index, line ->
        if (line.length > LONGEST_LINE) return@mapIndexedNotNull null
        val (rule, match) = rules.firstNotNullOfOrNull { rule -> rule.regex.find(line)?.let { rule to it } }
            ?: return@mapIndexedNotNull null
        val indentation = line.takeWhile { it.isWhitespace() }.sumOf { if (it == '\t') 4 else 1 }
        while (outer.isNotEmpty() && outer.last() >= indentation) outer.removeLast()
        val symbol = CodeSymbol(match.groupValues[2], rule.kind, index + 1, outer.size)
        outer.addLast(indentation)
        symbol
    }.toList()
}

private fun findHeadings(text: String): List<CodeSymbol> {
    var inCode = false
    return text.lineSequence().mapIndexedNotNull { index, line ->
        if (line.startsWith("```") || line.startsWith("~~~")) inCode = !inCode
        val match = if (inCode || line.length > LONGEST_LINE) null else heading.find(line)
        match?.let { CodeSymbol(it.groupValues[2], SymbolKind.Heading, index + 1, it.groupValues[1].length - 1) }
    }.toList()
}
