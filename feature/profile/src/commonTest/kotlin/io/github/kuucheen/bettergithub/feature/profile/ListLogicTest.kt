package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.profile.people.Member
import io.github.kuucheen.bettergithub.feature.profile.people.MemberFilter
import io.github.kuucheen.bettergithub.feature.profile.people.MemberRoleFilter
import io.github.kuucheen.bettergithub.feature.profile.repos.RepoFilter
import io.github.kuucheen.bettergithub.feature.profile.repos.RepoSort
import io.github.kuucheen.bettergithub.feature.profile.repos.RepoType
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamItem
import io.github.kuucheen.bettergithub.feature.profile.teams.teamTree
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ListLogicTest {
    private var requests = 0

    /** The numbers from 1 to 250, 100 at a time. */
    private val numbers = LocalList { cursor ->
        requests++
        val start = cursor?.toInt() ?: 0
        val end = minOf(start + 100, 250)
        Page((start + 1..end).toList(), end.toString().takeIf { end < 250 }, 250)
    }

    @Test
    fun loadsOnlyWhatIsNeeded() = runTest {
        val first = numbers.page(null)
        assertEquals((1..30).toList(), first.items)
        assertEquals(1, requests)
        assertEquals((31..60).toList(), numbers.page(first.nextCursor).items)
        assertEquals(1, requests)
        assertEquals(LoadProgress(100, 250), numbers.progress.value)
    }

    @Test
    fun showsMatchesOfThePagesLoadedSoFar() = runTest {
        val first = numbers.page(null) { it % 50 == 0 }
        assertEquals(listOf(50, 100), first.items)
        val second = numbers.page(first.nextCursor) { it % 50 == 0 }
        assertEquals(listOf(150, 200), second.items)
        assertEquals(listOf(250), numbers.page(second.nextCursor) { it % 50 == 0 }.items)
    }

    @Test
    fun removingDoesNotShiftLaterPages() = runTest {
        val first = numbers.page(null)
        numbers.remove { it == 3 }
        assertEquals((31..60).toList(), numbers.page(first.nextCursor).items)
        assertEquals(249, numbers.progress.value.total)
        numbers.keepLoaded()
        assertFalse(3 in numbers.page(null).items)
    }

    @Test
    fun endsWhenNothingMatches() = runTest {
        val page = numbers.page(null) { it > 1000 }
        assertTrue(page.items.isEmpty())
        assertNull(page.nextCursor)
        assertEquals(3, requests)
    }

    @Test
    fun sortsEverything() = runTest {
        assertEquals(250, numbers.page(null, order = compareByDescending { it }).items.first())
        assertEquals(3, requests)
    }

    @Test
    fun keepsWhatIsLoadedOnlyWhenTheFilterChanges() = runTest {
        numbers.page(null)
        numbers.keepLoaded()
        numbers.page(null)
        assertEquals(1, requests)
        numbers.page(null)
        assertEquals(2, requests)
    }

    @Test
    fun searchesRepositoriesOnlyWhenNecessary() {
        assertFalse(RepoFilter(type = RepoType.Forks, sort = RepoSort.Name).needsSearch)
        assertTrue(RepoFilter(type = RepoType.Mirrors).needsSearch)
        assertEquals(
            """ui in:name,description user:primer fork:false language:"C++" sort:stars-desc""",
            RepoFilter(" ui ", RepoType.Sources, "C++", RepoSort.Stars).searchQuery("primer"),
        )
        assertEquals("user:primer fork:true", RepoFilter(sort = RepoSort.Name).searchQuery("primer"))
    }

    @Test
    fun filtersMembers() {
        val mona = Member(PersonItem("1", UserSummary("mona", "Mona Lisa", "")), isOwner = true, hasTwoFactor = true)
        val unknown = mona.copy(isOwner = null, hasTwoFactor = null)
        assertTrue(MemberFilter("LISA", MemberRoleFilter.Owners).matches(mona))
        assertFalse(MemberFilter(role = MemberRoleFilter.Members).matches(mona))
        assertFalse(MemberFilter(role = MemberRoleFilter.Members).matches(unknown))
        assertFalse(MemberFilter(withoutTwoFactor = true).matches(unknown))
        assertTrue(MemberFilter(withoutTwoFactor = true).matches(mona.copy(hasTwoFactor = false)))
    }

    @Test
    fun opensBranchesOfTheTeamTree() {
        fun team(id: String) = TeamItem(id, null, id, id, "", isSecret = false, memberCount = 1, childCount = 1)
        val roots = listOf(team("a"), team("b"))
        val children = mapOf("a" to listOf(team("a1")))
        val tree = teamTree(roots, open = setOf("a", "a1"), children)
        assertEquals(listOf("a" to 0, "a1" to 1, "b" to 0), tree.map { it.team.id to it.depth })
        assertEquals(listOf(false, true, false), tree.map { it.isLoading })
    }
}
