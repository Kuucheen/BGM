package io.github.kuucheen.bettergithub.feature.search

import io.github.kuucheen.bettergithub.feature.search.explore.ExploreDocument
import io.github.kuucheen.bettergithub.feature.search.results.FragmentLine
import io.github.kuucheen.bettergithub.feature.search.results.HighlightedText
import io.github.kuucheen.bettergithub.feature.search.results.firstLineOf
import io.github.kuucheen.bettergithub.feature.search.results.inOneLine
import io.github.kuucheen.bettergithub.feature.search.results.toLines
import kotlin.test.Test
import kotlin.test.assertEquals

class ResultTextTest {
    @Test
    fun highlightsMoveWithTheIndentation() {
        val text = "half\n\tfun main() {\n\t\tprintln()\n\t}\n"
        val start = text.indexOf("println")
        val lines = HighlightedText(text, listOf(start..start + 6)).toLines()
        assertEquals(
            listOf(
                FragmentLine(0, "half", emptyList()),
                FragmentLine(1, "fun main() {", emptyList()),
                FragmentLine(2, "    println()", listOf(4..10)),
                FragmentLine(3, "}", emptyList()),
            ),
            lines,
        )
    }

    @Test
    fun longFragmentsStartShortlyBeforeTheMatch() {
        val text = (0..19).joinToString("\n") { "line $it" }
        val start = text.indexOf("line 10")
        assertEquals((8..13).toList(), HighlightedText(text, listOf(start..start + 3)).toLines().map { it.offset })
    }

    @Test
    fun findsTheLineOfAFragment() {
        assertEquals(3, firstLineOf("a\nb\nc d\ne", "d\ne"))
        assertEquals(null, firstLineOf("a", "b"))
    }

    @Test
    fun matchesAreShownInOneLine() {
        val text = "\n  val crash =\n    \"crash\" "
        val first = text.indexOf("crash")
        val second = text.lastIndexOf("crash")
        val line = HighlightedText(text, listOf(first until first + 5, second until second + 5, 9 until 4, 90 until 95)).inOneLine()
        assertEquals("val crash = \"crash\" ", line.text)
        assertEquals(listOf("crash", "crash", ""), line.highlights.map { line.text.substring(it) })
    }

    @Test
    fun readsExplorePages() {
        val page = ExploreDocument.parse(
            "---\nitems:\n  - a/one\n  - \"b/two\"\ndisplay_name: 'A: title'\nrelated: x, y\nshort_description: Two\n  lines.\nlogo:\n---\nSome *text*.\n\nMore.\n",
        )
        assertEquals("A: title", page.title)
        assertEquals(listOf("a/one", "b/two"), page.items)
        assertEquals("Two lines.", page.fields["short_description"])
        assertEquals(null, page.fields["logo"])
        assertEquals("Some *text*.\n\nMore.", page.body)
        assertEquals("Only text", ExploreDocument.parse("Only text").body)
    }
}
