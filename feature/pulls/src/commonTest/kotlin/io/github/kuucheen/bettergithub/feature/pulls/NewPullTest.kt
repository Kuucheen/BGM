package io.github.kuucheen.bettergithub.feature.pulls

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.pulls.create.BaseRepo
import io.github.kuucheen.bettergithub.feature.pulls.create.CommitMessage
import io.github.kuucheen.bettergithub.feature.pulls.create.NetworkRepo
import io.github.kuucheen.bettergithub.feature.pulls.create.NewPullPage
import io.github.kuucheen.bettergithub.feature.pulls.create.PullSide
import io.github.kuucheen.bettergithub.feature.pulls.create.PullTemplate
import io.github.kuucheen.bettergithub.feature.pulls.create.PullText
import io.github.kuucheen.bettergithub.feature.pulls.create.createInput
import io.github.kuucheen.bettergithub.feature.pulls.create.suggestPullText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NewPullTest {
    private val home = RepoId("cli", "cli")

    @Test
    fun branchesOfForksHaveTheirOwner() {
        listOf("trunk", "octocat:fix/a", "octocat:my-cli:fix").forEach { assertEquals(it, PullSide.parse(it, home).nameIn(home)) }
        assertEquals(PullSide(RepoId("octocat", "my-cli"), "fix"), PullSide.parse("octocat:my-cli:fix", home))
    }

    @Test
    fun textComesFromTheOnlyCommit() {
        val commit = CommitMessage.of("Fix the thing\n\nIt was broken.\n")
        assertEquals(PullText("Fix the thing", "It was broken.\n\n## Checklist"), suggestPullText(commit, "fix-thing", "## Checklist\n"))
    }

    @Test
    fun textComesFromTheBranchOtherwise() {
        assertEquals(PullText("Feature/dark mode", ""), suggestPullText(null, "feature/dark-mode", null))
    }

    @Test
    fun oneOfSeveralTemplatesIsTheDefault() {
        fun templates(vararg names: String) = base().copy(templates = names.map { PullTemplate(it, it) }).defaultTemplate?.name
        assertEquals("PULL_REQUEST_TEMPLATE.md", templates("bug.md", "PULL_REQUEST_TEMPLATE.md"))
        assertEquals("bug.md", templates("bug.md"))
        assertNull(templates("bug.md", "docs.md"))
    }

    private fun inputFor(head: PullSide) =
        createInput(NewPullPage(base(), "trunk", head), head, PullText("Title", "Text"), isDraft = true, maintainersCanPush = false)

    @Test
    fun branchesOfTheRepositoryItselfNeedNoOwner() {
        val input = inputFor(PullSide(home, "fix"))
        assertEquals("fix", input.headRefName)
        assertEquals(Optional.absent(), input.headRepositoryId)
        assertEquals(Optional.absent(), input.maintainerCanModify)
        assertEquals(Optional.present(true), input.draft)
    }

    @Test
    fun forksAreNamedByOwnerOrById() {
        val ofOther = inputFor(PullSide(RepoId("octocat", "cli"), "fix"))
        assertEquals("octocat:fix", ofOther.headRefName)
        assertEquals(Optional.absent(), ofOther.headRepositoryId)
        assertEquals(Optional.present(false), ofOther.maintainerCanModify)
        val ofSameOwner = inputFor(PullSide(RepoId("cli", "cli-fork"), "fix"))
        assertEquals("fix", ofSameOwner.headRefName)
        assertEquals(Optional.present("fork-id"), ofSameOwner.headRepositoryId)
    }

    private fun base() = BaseRepo(
        NetworkRepo("base-id", home, "trunk"),
        null,
        listOf(NetworkRepo("fork-id", RepoId("cli", "cli-fork"), "trunk")),
        emptyList(),
        "octocat",
        false,
    )
}
