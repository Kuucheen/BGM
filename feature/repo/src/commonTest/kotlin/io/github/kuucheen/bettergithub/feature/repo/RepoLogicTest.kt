package io.github.kuucheen.bettergithub.feature.repo

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.repo.create.License
import io.github.kuucheen.bettergithub.feature.repo.create.NewRepoForm
import io.github.kuucheen.bettergithub.feature.repo.create.RepoOwner
import io.github.kuucheen.bettergithub.feature.repo.create.repositoryName
import io.github.kuucheen.bettergithub.feature.repo.overview.ForkStatus
import io.github.kuucheen.bettergithub.feature.repo.overview.describe
import io.github.kuucheen.bettergithub.feature.repo.overview.licenseTitle
import io.github.kuucheen.bettergithub.feature.repo.overview.submoduleAddress
import io.github.kuucheen.bettergithub.feature.repo.people.ContributorStats
import io.github.kuucheen.bettergithub.feature.repo.people.toChanges
import kotlin.test.Test
import kotlin.test.assertEquals

class RepoLogicTest {
    private val repo = RepoId("octo", "app")
    private val organization = RepoOwner("octo-org", "", isOrganization = true)

    @Test
    fun submodulesOfAnyKindLeadToTheWeb() {
        val web = "https://github.com"
        assertEquals("https://github.com/other/lib", submoduleAddress(repo, "git@github.com:other/lib.git", web))
        assertEquals("https://github.com/other/lib", submoduleAddress(repo, "ssh://git@github.com/other/lib.git", web))
        assertEquals("https://github.com/octo/lib", submoduleAddress(repo, "../lib.git", web))
        assertEquals("https://github.com/other/lib", submoduleAddress(repo, "../../other/lib", web))
        assertEquals("https://gitlab.com/a/b", submoduleAddress(repo, "git://gitlab.com/a/b.git", web))
        assertEquals("https://git.example.com/octo/lib", submoduleAddress(repo, "../lib.git", "https://git.example.com"))
    }

    @Test
    fun namesGetTheSameReplacementsAsOnTheWebsite() {
        assertEquals("my-new-app", repositoryName(" my new  app "))
        assertEquals("a.b_c-d", repositoryName("a.b_c-d"))
        assertEquals("caf-", repositoryName("café"))
    }

    @Test
    fun repositoriesOfOrganizationsAreCreatedThere() {
        val form = NewRepoForm(
            organization, "app", isPrivate = true, addReadme = true, gitignore = "Kotlin", license = License("mit", "MIT License"),
        )
        assertEquals("/orgs/octo-org/repos", form.endpoint)
        assertEquals(
            """{"name":"app","private":true,"auto_init":true,"gitignore_template":"Kotlin","license_template":"mit"}""",
            form.toRequest().toString(),
        )
        assertEquals("/user/repos", form.copy(owner = RepoOwner("octo", "", isOrganization = false)).endpoint)
    }

    @Test
    fun templatesReplaceTheInitialFiles() {
        val form = NewRepoForm(organization, "app", template = repo, includeAllBranches = true, addReadme = true)
        assertEquals("/repos/octo/app/generate", form.endpoint)
        assertEquals("""{"owner":"octo-org","name":"app","private":false,"include_all_branches":true}""", form.toRequest().toString())
    }

    @Test
    fun forkStatusIsWordedLikeOnTheWebsite() {
        val status = ForkStatus(repo, "main", "abc", ahead = 1, behind = 2)
        assertEquals("This branch is 1 commit ahead of, 2 commits behind octo/app:main.", status.describe())
        assertEquals("This branch is up to date with octo/app:main.", status.copy(ahead = 0, behind = 0).describe())
    }

    @Test
    fun unknownLicensesAreJustCalledLicense() {
        assertEquals("MIT license", licenseTitle("MIT License", "MIT"))
        assertEquals("License", licenseTitle("Other", "NOASSERTION"))
    }

    @Test
    fun changesAreLeftOutWhenGitHubDoesNotCountLines() {
        val counted = ContributorStats(ContributorStats.Author("a"), listOf(ContributorStats.Week(3, 1), ContributorStats.Week(2, 0)))
        val uncounted = ContributorStats(ContributorStats.Author("b"), listOf(ContributorStats.Week(0, 0)))
        val changes = listOf(counted, uncounted, ContributorStats(author = null)).toChanges()
        assertEquals(setOf("a"), changes.keys)
        assertEquals(5, changes.getValue("a").additions)
    }
}
