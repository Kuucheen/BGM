package io.github.kuucheen.bettergithub.feature.code.edit

import kotlin.test.Test
import kotlin.test.assertEquals

class TextFormatTest {
    private fun edit(stored: String, change: (String) -> String): String = TextFormat(stored).run { apply(change(text)) }

    @Test
    fun keepsMarksAndEndings() {
        listOf("", "a", "a\n", "a\r\nb", "\uFEFFa\r\nb\r\n", "a\nb\r\nc\n\r\n", "\r\n", "a\rb\n").forEach { assertEquals(it, edit(it) { text -> text }) }
        assertEquals("\uFEFFx\r\nb", edit("\uFEFFa\r\nb") { it.replace("a", "x") })
        assertEquals("a\r\nnew\r\nb\r\n", edit("a\r\nb\r\n") { it.replace("a\n", "a\nnew\n") })
    }

    @Test
    fun onlyChangedLinesGetOtherEndings() {
        assertEquals("a\r\nb\nx\r\nd\r\n", edit("a\r\nb\nc\r\nd\r\n") { it.replace("c", "x") })
        assertEquals("b\nnew\nc\r\nd", edit("a\nb\nc\r\nd") { it.removePrefix("a\n").replace("b\n", "b\nnew\n") })
    }

    @Test
    fun pastedLinesFollowTheFile() {
        assertEquals("a\nb\nc", edit("a") { "a\r\nb\r\nc" })
        assertEquals("a\r\nb\r\nc\r\n", edit("a\r\n") { "a\nb\r\nc\n" })
    }

    @Test
    fun routesNameFoldersOrFiles() {
        assertEquals("", suggestedPath(""))
        assertEquals(".github/workflows/", suggestedPath(".github/workflows"))
        assertEquals("docs/README.md", suggestedPath("docs/README.md"))
        assertEquals("LICENSE", suggestedPath("LICENSE"))
        assertEquals("a.b/", suggestedPath("a.b/"))
    }
}
