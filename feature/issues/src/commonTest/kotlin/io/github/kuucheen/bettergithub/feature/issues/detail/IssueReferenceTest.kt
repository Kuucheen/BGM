package io.github.kuucheen.bettergithub.feature.issues.detail

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IssueReferenceTest {
    private val repo = RepoId("octo", "app")

    @Test
    fun understandsNumbersAndLinks() {
        assertEquals(repo to 12, parseIssueReference("#12", repo))
        assertEquals(repo to 12, parseIssueReference(" 12 ", repo))
        assertEquals(RepoId("cli", "cli") to 7, parseIssueReference("cli/cli#7", repo))
        assertEquals(RepoId("cli", "cli") to 7, parseIssueReference("https://github.com/cli/cli/issues/7", repo))
        assertEquals(RepoId("a", "b") to 7, parseIssueReference("https://git.example.com/a/b/issues/7", repo, "git.example.com"))
    }

    @Test
    fun leavesOtherTextToTheSearch() {
        assertNull(parseIssueReference("crash on start", repo))
        assertNull(parseIssueReference("https://github.com/cli/cli", repo))
        assertNull(parseIssueReference("", repo))
    }

    @Test
    fun movesWithinTheList() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), list.moved("a", 1))
        assertEquals(listOf("c", "a", "b"), list.moved("c", -2))
        assertEquals(list, list.moved("a", -1))
    }
}
