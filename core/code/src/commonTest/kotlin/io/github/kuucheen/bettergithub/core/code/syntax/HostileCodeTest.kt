package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.tokensOf
import kotlin.test.Test
import kotlin.test.assertTrue

class HostileCodeTest {
    private val patterns = listOf(
        "{", "(", "/*", "\"\${", "`\${", "\"#{", "\"$(", "$(", "<a b={", "<<A <<B ", "```\n", "> ", "[", "<!--", "@\"", "/[", "a:", "<?php ", "{{", "`",
    )

    /** Opening things without closing them must neither overflow the stack nor take forever. */
    @Test
    fun codeInsideCodeEnds() = Languages.all.forEach { language ->
        patterns.forEach { pattern ->
            val code = pattern.repeat(20_000 / pattern.length)
            val tokens = tokensOf(code, language.grammar)
            assertTrue(tokens.size == 0 || tokens.end(tokens.size - 1) <= code.length, "${language.title}: $pattern")
        }
    }
}
