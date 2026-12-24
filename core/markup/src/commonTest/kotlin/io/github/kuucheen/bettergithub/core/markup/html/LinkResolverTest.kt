package io.github.kuucheen.bettergithub.core.markup.html

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertEquals

class LinkResolverTest {
    private val readme = LinkResolver(RepoId("primer", "react"), "main", "packages/react")

    @Test
    fun absoluteLinksStayAsTheyAre() {
        assertEquals("https://example.com/a?b#c", readme.link("https://example.com/a?b#c"))
        assertEquals("mailto:a@example.com", readme.link("mailto:a@example.com"))
        assertEquals("https://example.com", readme.link("//example.com"))
    }

    @Test
    fun relativeLinksStartInTheFolderOfTheDocument() {
        assertEquals("https://github.com/primer/react/blob/main/packages/react/docs/a.md#usage", readme.link("docs/a.md#usage"))
        assertEquals("https://github.com/primer/react/blob/main/LICENSE", readme.link("../../LICENSE"))
        assertEquals("https://github.com/primer/react/blob/main/CONTRIBUTING.md", readme.link("/CONTRIBUTING.md"))
        assertEquals("https://github.com/primer/react/tree/main/packages/styled", readme.link("../styled"))
        assertEquals("https://github.com/primer/react/tree/main", readme.link("../.."))
    }

    @Test
    fun withoutARefTheDefaultBranchIsUsed() {
        assertEquals("https://github.com/a/b/blob/HEAD/c.md", LinkResolver(RepoId("a", "b")).link("c.md"))
    }

    @Test
    fun linksIntoTheDocumentLoseGitHubsPrefix() {
        assertEquals("#usage", readme.link("#user-content-Usage"))
        assertEquals("#über-uns", readme.link("#%C3%BCber-uns"))
    }

    @Test
    fun imagesAreLoadedAsFiles() {
        assertEquals("https://raw.githubusercontent.com/primer/react/main/packages/react/a.png", readme.image("./a.png?raw=true"))
        assertEquals("https://raw.githubusercontent.com/a/b/main/docs/c.png", readme.image("https://github.com/a/b/blob/main/docs/c.png?raw=true"))
        assertEquals("https://github.com/user-attachments/assets/1", readme.image("https://github.com/user-attachments/assets/1"))
    }

    @Test
    fun otherGitHubServersKeepTheirAddress() {
        val links = LinkResolver(RepoId("a", "b"), "main", webUrl = "https://git.example.com")
        assertEquals("https://git.example.com/a/b/blob/main/c.md", links.link("c.md"))
    }
}
