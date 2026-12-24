package io.github.kuucheen.bettergithub.feature.repo

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.repo.wiki.expandWikiLinks
import io.github.kuucheen.bettergithub.feature.repo.wiki.linkedPages
import io.github.kuucheen.bettergithub.feature.repo.wiki.resolveWikiLinks
import kotlin.test.Test
import kotlin.test.assertEquals

class WikiLinksTest {
    private val repo = RepoId("octo", "app")

    @Test
    fun wikiLinksBecomeMarkdown() {
        assertEquals("[Getting Started](https://github.com/octo/app/wiki/Getting-Started)", expandWikiLinks("[[Getting Started]]", repo))
        assertEquals("[here](https://github.com/octo/app/wiki/FAQ#top)", expandWikiLinks("[[here|FAQ#top]]", repo))
        assertEquals("![](https://raw.githubusercontent.com/wiki/octo/app/img/a.png)", expandWikiLinks("[[/img/a.png]]", repo))
        assertEquals("[site](https://example.com)", expandWikiLinks("[[site|https://example.com]]", repo))
    }

    @Test
    fun codeIsLeftAlone() {
        val text = "use `[[ -f x ]]`\n```sh\nif [[ -f x ]]; then\n```"
        assertEquals(text, expandWikiLinks(text, repo))
    }

    @Test
    fun relativeAddressesStartInTheWiki() {
        assertEquals("""<a href="https://github.com/octo/app/wiki/FAQ">""", resolveWikiLinks("""<a href="FAQ.md">""", repo))
        assertEquals("""<img src="https://raw.githubusercontent.com/wiki/octo/app/a.png">""", resolveWikiLinks("""<img src="./a.png">""", repo))
        val absolute = """<a href="#top"></a><a href="/octo/app/issues"></a><a href="mailto:a@example.com"></a><a href="https://example.com"></a>"""
        assertEquals(absolute, resolveWikiLinks(absolute, repo))
    }

    @Test
    fun pagesAreFoundInLinks() {
        val html = """<a href="https://github.com/octo/app/wiki/FAQ#a"></a><a href="/octo/app/wiki/Home"></a><a href="https://github.com/octo/app/wiki/FAQ"></a>"""
        assertEquals(listOf("FAQ", "Home"), linkedPages(html, repo))
    }
}
