package io.github.kuucheen.bettergithub.feature.releases.packages

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
enum class PackageType(val title: String, val key: String) {
    @SerialName("container") Container("Container", "container"),
    @SerialName("npm") Npm("npm", "npm"),
    @SerialName("maven") Maven("Maven", "maven"),
    @SerialName("rubygems") RubyGems("RubyGems", "rubygems"),
    @SerialName("nuget") NuGet("NuGet", "nuget"),
    @SerialName("docker") Docker("Docker", "docker"),
}

@Serializable
data class PackageInfo(
    val id: Long,
    val name: String,
    val packageType: PackageType,
    val versionCount: Int = 0,
    val visibility: String = "public",
    val htmlUrl: String,
    val updatedAt: Instant,
    val description: String? = null,
    val repository: Repository? = null,
) {
    @Serializable
    data class Repository(val name: String, val fullName: String)
}

@Serializable
data class PackageVersion(
    val id: Long,
    val name: String,
    val updatedAt: Instant,
    val htmlUrl: String? = null,
    val deletedAt: Instant? = null,
    val metadata: Metadata? = null,
) {
    /** Images are named by their digest and addressed by tags. */
    val tags: List<String> get() = metadata?.container?.tags.orEmpty()

    /** What people call this version. */
    val title: String get() = tags.firstOrNull() ?: name

    @Serializable
    data class Metadata(val container: Container? = null)

    @Serializable
    data class Container(val tags: List<String> = emptyList())
}

@Serializable
internal data class PackageOwner(val login: String, val type: String = "User") {
    val isOrganization: Boolean get() = type == "Organization"

    /** Where the packages of this account are found in the API. */
    val path: String get() = if (isOrganization) "/orgs/$login" else "/users/$login"
}

internal suspend fun GitHubClient.packageOwner(login: String): PackageOwner = get("/users/$login")

/** Names can contain slashes, for example `charts/web`. */
internal fun PackageOwner.packagePath(type: String, name: String): String = "$path/packages/$type/${name.encodeURLPathPart()}"

/** How to install a version from GitHub's registries, as shown at the top of a package on github.com. Null means the newest version. */
internal fun installCommand(type: PackageType, owner: String, name: String, version: PackageVersion?): String {
    // GitHub's registries only accept lower case names of accounts.
    val account = owner.lowercase()
    return when (type) {
        PackageType.Container -> "docker pull ghcr.io/$account/${name.lowercase()}" + version.imageReference()
        PackageType.Docker -> "docker pull docker.pkg.github.com/$account/${name.lowercase()}" + version.imageReference()
        PackageType.Npm -> "npm install @$account/${name.substringAfter('/')}" + version?.let { "@${it.name}" }.orEmpty()
        PackageType.RubyGems ->
            "gem install $name" + version?.let { " --version \"${it.name}\"" }.orEmpty() + " --source \"https://rubygems.pkg.github.com/$account\""
        PackageType.NuGet -> "dotnet add PROJECT package $name" + version?.let { " --version ${it.name}" }.orEmpty()
        PackageType.Maven -> """
            <dependency>
              <groupId>${name.substringBeforeLast('.')}</groupId>
              <artifactId>${name.substringAfterLast('.')}</artifactId>
              <version>${version?.name ?: "VERSION"}</version>
            </dependency>
        """.trimIndent()
    }
}

private fun PackageVersion?.imageReference(): String = when {
    this == null -> ":latest"
    tags.isNotEmpty() -> ":${tags.first()}"
    else -> "@$name"
}
