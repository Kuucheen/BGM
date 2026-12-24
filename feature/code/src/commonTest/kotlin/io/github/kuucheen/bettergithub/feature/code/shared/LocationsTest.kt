package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.code.compare.CompareSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LocationsTest {
    private val repo = RepoId("cli", "cli")

    @Test
    fun branchNamesWithSlashesTakePartsOfThePath() {
        val divisions = otherDivisions(Location(repo, "feature", "login/src")).map { it.ref to it.path }
        assertEquals(listOf("feature/login" to "src", "feature/login/src" to ""), divisions)
        assertEquals("trunk", otherDivisions(Location(repo, "refs", "heads/trunk/docs"))[1].ref)
    }

    @Test
    fun escapesPathsButKeepsFolders() {
        assertEquals("a%20b/%C3%BC%23.md", "a b/ü#.md".encodePath())
        assertEquals("feature%2Fx", "feature/x".encodeSegment())
    }

    @Test
    fun knowsWhichBranchNamesGitAccepts() {
        listOf("main", "feature/x-1", "v1.0").forEach { assertNull(branchNameProblem(it), it) }
        listOf("", "a b", "a..b", "/a", "a/", "a.lock", "a/.b", "-a", "a~1").forEach { assertNotNull(branchNameProblem(it), it) }
        assertEquals("my-new-branch", suggestBranchName(" my new  branch "))
    }

    @Test
    fun submodulesLeadToTheirRepository() {
        val inApp = SubmoduleTarget.InApp(Route.Tree(RepoId("square", "okio"), "abc"))
        listOf("https://github.com/square/okio.git", "git@github.com:square/okio.git", "ssh://git@github.com/square/okio").forEach {
            assertEquals(inApp, submoduleTarget(it, "abc", repo, "github.com"))
        }
        assertEquals(SubmoduleTarget.InApp(Route.Tree(RepoId("cli", "go-gh"), "abc")), submoduleTarget("../go-gh.git", "abc", repo, "github.com"))
        assertEquals(SubmoduleTarget.Web("https://gitlab.com/a/b"), submoduleTarget("https://gitlab.com/a/b.git", "abc", repo, "github.com"))
        assertNull(submoduleTarget("/srv/git/x", "abc", repo, "github.com"))
    }

    @Test
    fun comparisonsNameForksOnlyWhenNeeded() {
        listOf("main", "octocat:feature/x", "octocat:my-cli:main").forEach { assertEquals(it, CompareSide.parse(it, repo).nameIn(repo)) }
        assertEquals("main", CompareSide(repo, "main").nameIn(repo))
    }
}
