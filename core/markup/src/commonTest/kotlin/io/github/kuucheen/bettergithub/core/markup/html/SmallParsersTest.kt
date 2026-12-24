package io.github.kuucheen.bettergithub.core.markup.html

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SmallParsersTest {
    @Test
    fun colors() {
        assertEquals(0xFF0969DA, parseCssColor("#0969DA"))
        assertEquals(0xFFAABBCC, parseCssColor(" #abc"))
        assertEquals(0x800969DA, parseCssColor("#0969DA80"))
        assertEquals(0xFF0969DA, parseCssColor("rgb(9, 105, 218)"))
        assertEquals(0x80FF0000, parseCssColor("rgb(100% 0% 0% / 50%)"))
        assertEquals(0xFF00FF00, parseCssColor("hsl(120, 100%, 50%)"))
        assertEquals(0xFFFF0000, parseCssColor("hsl(360, 100%, 50%)"))
        assertNull(parseCssColor("red"))
        assertNull(parseCssColor("#xyz"))
        assertNull(parseCssColor("rgb(1, 2)"))
    }

    @Test
    fun listNumbers() {
        assertEquals("4.", numberLabel(4, "", 0))
        assertEquals("iv.", numberLabel(4, "", 1))
        assertEquals("d.", numberLabel(4, "", 2))
        assertEquals("ab.", numberLabel(28, "a", 0))
        assertEquals("MCMXCIX.", numberLabel(1999, "I", 0))
        assertEquals("0.", numberLabel(0, "i", 0))
    }

    @Test
    fun someClassesDependOnWhatIsAroundThem() {
        assertEquals(SyntaxToken.Variable, syntaxToken(setOf("pl-v"), emptySet()))
        assertEquals(SyntaxToken.Constant, syntaxToken(setOf("pl-v"), setOf("pl-s")))
        assertNull(syntaxToken(setOf("pl-s1"), emptySet()))
        assertNull(syntaxToken(setOf("pl-kos"), emptySet()))
    }
}
