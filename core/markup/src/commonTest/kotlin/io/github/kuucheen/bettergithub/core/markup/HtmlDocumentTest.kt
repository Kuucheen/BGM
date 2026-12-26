package io.github.kuucheen.bettergithub.core.markup

import io.github.kuucheen.bettergithub.core.markup.html.Block
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HtmlDocumentTest {
    private fun document(html: String) = HtmlDocument.parse(html, LinkResolver())

    @Test
    fun headingsKnowTheirPosition() {
        val document = document(
            """<div class="markdown-heading"><h1>Title</h1><a id="user-content-title" class="anchor"></a></div>
            <ul><li>a</li><li>b</li></ul>
            <div class="markdown-heading"><h2><img alt="logo" src="https://example.com/a.png"> Usage</h2><a id="user-content-usage" class="anchor"></a></div>""",
        )
        assertEquals(listOf(HtmlHeading("Title", 1, "title", 0), HtmlHeading("logo Usage", 2, "usage", 3)), document.headings)
        assertEquals(3, document.positionOf("#user-content-usage"))
        assertNull(document.positionOf("#nowhere"))
    }

    @Test
    fun namesInsideListsLeadToTheirItem() {
        val document = document("""<ul><li>a</li><li>b<ul><li><a name="user-content-deep"></a>c</li></ul></li></ul>""")
        assertEquals(1, document.positionOf("deep"))
    }

    @Test
    fun gapsFollowGitHub() {
        val document = document("<p>a</p><h2>b</h2><p>c</p><ul><li>d</li><li>e</li></ul><ul><li><p>f</p></li><li><p>g</p></li></ul>")
        assertEquals(listOf(0, 24, 16, 16, 4, 16, 16), document.sections.map { it.gapBefore })
    }

    @Test
    fun longTablesAreSplitBetweenConnectedRows() {
        val rows = (1..50).joinToString("") { if (it == 20) "<tr><td rowspan=\"3\">$it</td></tr>" else "<tr><td>$it</td></tr>" }
        val parts = document("<table><tbody>$rows</tbody></table>").sections.map { (it.block as Block.Table).rows }
        assertEquals(listOf(0..21, 22..41, 42..49), parts)
    }

    @Test
    fun onlyImagesThatNeedItAreMeasured() {
        val html = """
            <p>Text <img src="https://a.com/1.png"> <img src="https://a.com/2.png" width="10" height="10"></p>
            <p>Text <img class="emoji" src="https://a.com/3.png"></p>
            <table><tr><td><picture>
            <source media="(prefers-color-scheme: dark)" srcset="https://a.com/4.png"><img src="https://a.com/5.png" width="10">
            </picture></td></tr></table>
        """.trimIndent()
        assertEquals(listOf("https://a.com/1.png", "https://a.com/4.png"), document(html).imagesWithoutSize(isDark = true))
        assertEquals(listOf("https://a.com/1.png", "https://a.com/5.png"), document(html).imagesWithoutSize(isDark = false))
    }
}
