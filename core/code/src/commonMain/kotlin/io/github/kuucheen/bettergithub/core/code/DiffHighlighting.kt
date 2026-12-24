package io.github.kuucheen.bettergithub.core.code

import io.github.kuucheen.bettergithub.core.code.syntax.Grammar
import io.github.kuucheen.bettergithub.core.code.syntax.Languages
import io.github.kuucheen.bettergithub.core.code.syntax.PhpGrammar
import io.github.kuucheen.bettergithub.core.code.syntax.TokenType

/** The colors of the code in a patch, and the words that changed within lines. Both are found by the index of a line. */
internal class DiffHighlighting(private val tokens: Array<LineTokens?>, private val words: Array<List<IntRange>>) {
    fun tokensOf(index: Int): LineTokens? = tokens[index]

    fun changedWordsOf(index: Int): List<IntRange> = words[index]
}

internal fun highlightDiff(path: String, lines: List<DiffLine>): DiffHighlighting {
    val tokens = arrayOfNulls<LineTokens>(lines.size)
    val words = Array(lines.size) { emptyList<IntRange>() }
    val grammar = Languages.ofFile(path)?.grammar
    var start = 0
    while (start < lines.size) {
        var end = start + 1
        while (end < lines.size && lines[end].kind != DiffLineKind.Hunk) end++
        if (grammar != null) {
            val hunk = start until end
            // Unchanged lines get the colors of the new version, which is highlighted last.
            if (hunk.any { lines[it].kind == DiffLineKind.Deletion }) highlightSide(lines, hunk, DiffSide.Left, grammar, tokens)
            highlightSide(lines, hunk, DiffSide.Right, grammar, tokens)
        }
        start = end
    }
    findChangedWords(lines, words)
    return DiffHighlighting(tokens, words)
}

private fun highlightSide(lines: List<DiffLine>, hunk: IntRange, side: DiffSide, grammar: Grammar, result: Array<LineTokens?>) {
    val text = StringBuilder()
    val starts = ArrayList<Pair<Int, Int>>()
    hunk.forEach { index ->
        if (lines[index].numberOn(side) == null) return@forEach
        starts += index to text.length
        text.append(lines[index].text).append('\n')
    }
    val prefix = missingContext(text, grammar)
    val tokens = tokensOf(prefix + text, grammar)
    starts.forEach { (index, start) -> result[index] = LineTokens(tokens, start + prefix.length) }
}

/** A hunk can start in the middle of a comment or of PHP code. Returns what has to come before it to see that. */
private fun missingContext(text: CharSequence, grammar: Grammar): String {
    if (grammar === PhpGrammar && "<?" !in text) return "<?php\n"
    val close = text.indexOf("*/")
    val startsInComment = close >= 0 && text.indexOf("/*").let { it < 0 || it > close } && grammar.hasBlockComments()
    return if (startsInComment) "/*\n" else ""
}

private fun Grammar.hasBlockComments(): Boolean = tokensOf("/* */", this).let { it.size == 1 && it.type(0) == TokenType.Comment }

private fun findChangedWords(lines: List<DiffLine>, result: Array<List<IntRange>>) {
    var index = 0
    while (index < lines.size) {
        if (!lines[index].isChange) {
            index++
            continue
        }
        val block = changeAt(lines, index)
        block.deletions.zip(block.additions).forEach { (old, new) ->
            val changes = wordChanges(lines[old].text, lines[new].text) ?: return@forEach
            result[old] = changes.old
            result[new] = changes.new
        }
        index = block.end
    }
}
