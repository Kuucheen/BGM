package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PageTest {
    private fun prepare(html: String) = prepareContent(html, LinkResolver(RepoId("octo-org", "octo-repo"), ref = "main", folder = "docs"))

    @Test
    fun onlyTheDocumentIsLeft() {
        val html = """<div id="file"><article class="markdown-body"><p>Text</p><script>alert(1)</script></article></div>"""
        assertEquals("<p>Text</p>", prepare(html))
    }

    @Test
    fun addressesBecomeAbsolute() {
        val raw = "https://raw.githubusercontent.com/octo-org/octo-repo/main/docs"
        assertContains(prepare("""<a href="guide.md">Guide</a>"""), "https://github.com/octo-org/octo-repo/blob/main/docs/guide.md")
        assertContains(prepare("""<img src="a.png">"""), "$raw/a.png")
        assertContains(prepare("""<picture><source srcset="a.png 1x, b.png 2x"></picture>"""), "\"$raw/a.png 1x, $raw/b.png 2x\"")
        assertContains(prepare("""<a href="#part">Part</a>"""), "href=\"#part\"")
    }

    @Test
    fun onlyLinksToTheImageItselfOpenIt() {
        assertContains(prepare("""<a href="a.png"><img src="a.png"></a>"""), "data-opens-image")
        assertFalse("data-opens-image" in prepare("""<a href="https://example.com/"><img src="a.png"></a>"""))
    }

    @Test
    fun knownSizesAreNoted() {
        val sizes = mapOf("https://example.com/light.png" to Size(800f, 600f), "https://example.com/dark.png" to Size(90.5f, 20f))
        val picture = """<picture><source srcset="https://example.com/dark.png"><img src="https://example.com/light.png"></picture>"""
        val html = """$picture<img src="https://example.com/a.png">"""
        val content = prepareContent(html, LinkResolver(), sizes::get)
        assertContains(content, """<source srcset="https://example.com/dark.png" data-size="90.5x20.0">""")
        assertContains(content, """<img src="https://example.com/light.png" data-size="800.0x600.0">""")
        assertContains(content, """<img src="https://example.com/a.png">""")
    }

    @Test
    fun colorsHaveTheirAlphaAtTheEnd() {
        assertEquals("#11223380", Color(0x80112233).toCss())
        assertContains(PrimerThemes.Dark.toCssVariables(), "--bgColor-default:#0d1117ff;")
    }
}
