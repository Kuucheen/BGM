package io.github.kuucheen.bettergithub.feature.releases

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.releases.edit.ReleaseForm
import io.github.kuucheen.bettergithub.feature.releases.packages.PackageOwner
import io.github.kuucheen.bettergithub.feature.releases.packages.PackageType
import io.github.kuucheen.bettergithub.feature.releases.packages.PackageVersion
import io.github.kuucheen.bettergithub.feature.releases.packages.installCommand
import io.github.kuucheen.bettergithub.feature.releases.packages.packagePath
import io.github.kuucheen.bettergithub.feature.releases.releases.SourceArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ReleaseLogicTest {
    private val form = ReleaseForm(
        tag = "v2.0", target = "main", title = " Two ", notes = "New", isLatest = true, discussionCategory = "Announcements",
    )

    @Test
    fun publishedReleasesCanBeLatestAndDiscussed() {
        assertEquals(
            """{"tag_name":"v2.0","target_commitish":"main","name":"Two","body":"New","draft":false,"prerelease":false,"make_latest":"true","discussion_category_name":"Announcements"}""",
            form.toRequest(asDraft = false).toString(),
        )
    }

    @Test
    fun draftsLeaveOutWhatGitHubRefuses() {
        assertEquals(
            """{"tag_name":"v2.0","target_commitish":"main","name":"Two","body":"New","draft":true,"prerelease":false}""",
            form.toRequest(asDraft = true).toString(),
        )
    }

    @Test
    fun preReleasesAreNeverLatest() {
        assertEquals("\"false\"", form.copy(isPrerelease = true).toRequest(asDraft = false)["make_latest"].toString())
    }

    @Test
    fun archivesAreNamedLikeGitHubDoes() {
        val repo = RepoId("cli", "cli")
        assertEquals("cli-2.0.1.zip", SourceArchive.Zip.fileName(repo, "v2.0.1"))
        assertEquals("cli-vnext-1.tar.gz", SourceArchive.Tar.fileName(repo, "vnext/1"))
        assertEquals(
            "https://api.github.com/repos/cli/cli/tarball/refs/tags/v1", SourceArchive.Tar.address("https://api.github.com", repo, "v1"),
        )
    }

    @Test
    fun packageNamesWithSlashesAreEncoded() {
        assertEquals(
            "/orgs/Octo/packages/container/charts%2Fweb", PackageOwner("Octo", "Organization").packagePath("container", "charts/web"),
        )
        assertEquals("/users/octo/packages/npm/app", PackageOwner("octo").packagePath("npm", "app"))
    }

    @Test
    fun everyRegistryHasItsOwnInstallCommand() {
        val tagged = version("sha256:abc", "1.2")
        assertEquals("docker pull ghcr.io/octo/app:1.2", installCommand(PackageType.Container, "Octo", "app", tagged))
        assertEquals("docker pull ghcr.io/octo/app@sha256:abc", installCommand(PackageType.Container, "Octo", "app", version("sha256:abc")))
        assertEquals("npm install @octo/app@1.0.0", installCommand(PackageType.Npm, "Octo", "app", version("1.0.0")))
        assertEquals("dotnet add PROJECT package App", installCommand(PackageType.NuGet, "Octo", "App", null))
        val maven = installCommand(PackageType.Maven, "Octo", "com.octo.app", version("1.0"))
        assertEquals(
            listOf("<groupId>com.octo</groupId>", "<artifactId>app</artifactId>", "<version>1.0</version>"),
            maven.lines().drop(1).dropLast(1).map { it.trim() },
        )
    }

    private fun version(name: String, vararg tags: String) = PackageVersion(
        id = 1,
        name = name,
        updatedAt = Instant.fromEpochSeconds(0),
        metadata = PackageVersion.Metadata(PackageVersion.Container(tags.toList())),
    )
}
