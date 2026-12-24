package io.github.kuucheen.bettergithub.core.conversation

import kotlin.test.Test
import kotlin.test.assertEquals

class HelpersTest {
    @Test
    fun findsWhatChanged() {
        assertEquals(listOf("c") to listOf("a"), changes(from = listOf("a", "b"), to = listOf("b", "c")))
        assertEquals(emptyList<String>() to emptyList(), changes(listOf("a"), listOf("a")))
    }

    @Test
    fun namesBranchesLikeGitHub() {
        assertEquals("12-fix-crash-in-gh-pr-create", branchName(12, "Fix: crash in `gh pr create`!"))
        assertEquals("7-größe-ändern", branchName(7, "Größe ändern"))
        assertEquals("3", branchName(3, "???"))
    }

    @Test
    fun quotesEveryLine() = assertEquals("> a\n>\n> b\n\n", quoted("a\n\nb\n"))

    @Test
    fun keepsSelectedEntriesInPanels() {
        fun items(query: String) = panelItems(found = listOf("b2", "c"), selected = listOf("a", "b1"), query = query, key = { it.first() })
        assertEquals(listOf("a", "b1", "c"), items(""))
        assertEquals(listOf("b1", "c"), items("x"))
    }
}
