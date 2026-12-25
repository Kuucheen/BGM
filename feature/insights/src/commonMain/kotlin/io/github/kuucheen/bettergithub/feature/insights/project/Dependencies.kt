@file:OptIn(ExperimentalSerializationApi::class)

package io.github.kuucheen.bettergithub.feature.insights.project

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** The parts of an SPDX document the app uses. The format has its own names, which are not in GitHub's snake_case. */
@Serializable
internal data class SbomResponse(val sbom: Sbom)

@Serializable
internal data class Sbom(val packages: List<SbomPackage> = emptyList(), val relationships: List<Relationship> = emptyList()) {
    @Serializable
    data class SbomPackage(
        val name: String,
        @JsonNames("SPDXID") val id: String,
        @JsonNames("versionInfo") val version: String? = null,
        @JsonNames("licenseConcluded") val concludedLicense: String? = null,
        @JsonNames("licenseDeclared") val declaredLicense: String? = null,
        @JsonNames("externalRefs") val references: List<Reference> = emptyList(),
    )

    /** [locator] is an address such as `pkg:npm/react@19.0.0`. */
    @Serializable
    data class Reference(@JsonNames("referenceLocator") val locator: String)

    @Serializable
    data class Relationship(
        @JsonNames("spdxElementId") val from: String,
        @JsonNames("relatedSpdxElement") val to: String,
        @JsonNames("relationshipType") val type: String,
    )
}

/** Where packages come from. [type] is the name in package addresses, [page] the address of a package's page. */
internal enum class Ecosystem(val type: String, val title: String, val page: (String) -> String) {
    Actions("githubactions", "GitHub Actions", { "https://github.com/${it.split('/').take(2).joinToString("/")}" }),
    Cargo("cargo", "Rust", { "https://crates.io/crates/$it" }),
    Composer("composer", "Composer", { "https://packagist.org/packages/$it" }),
    Go(
        "golang",
        "Go",
        { if (it.startsWith("github.com/")) "https://${it.split('/').take(3).joinToString("/")}" else "https://pkg.go.dev/$it" },
    ),
    Maven("maven", "Maven", { "https://central.sonatype.com/artifact/${it.replace(':', '/')}" }),
    Npm("npm", "npm", { "https://www.npmjs.com/package/$it" }),
    NuGet("nuget", "NuGet", { "https://www.nuget.org/packages/$it" }),
    Pip("pypi", "pip", { "https://pypi.org/project/$it" }),
    Pub("pub", "Pub", { "https://pub.dev/packages/$it" }),
    RubyGems("gem", "RubyGems", { "https://rubygems.org/gems/$it" }),
    Swift("swift", "Swift", { "https://${it.removePrefix("https://")}" });

    companion object {
        fun ofAddress(address: String): Ecosystem? {
            val type = address.removePrefix("pkg:").substringBefore('/')
            return entries.firstOrNull { it.type == type }
        }
    }
}

internal data class Dependency(
    val id: String,
    val name: String,
    val version: String?,
    val license: String?,
    val ecosystem: Ecosystem?,
    /** Named in a manifest of the repository, rather than only needed by another dependency. */
    val isDirect: Boolean,
) {
    val url: String? get() = ecosystem?.page?.invoke(name)
}

/** Direct dependencies first. The document also contains the repository itself, which is left out. */
internal fun Sbom.toDependencies(): List<Dependency> {
    val roots = relationships.filter { it.type == "DESCRIBES" }.map { it.to }.toSet()
    val direct = relationships.filter { it.type == "DEPENDS_ON" && it.from in roots }.map { it.to }.toSet()
    return packages.filterNot { it.id in roots }.distinctBy { it.id }.map { entry ->
        Dependency(
            id = entry.id,
            name = entry.name,
            version = entry.version?.ifBlank { null },
            license = listOf(entry.concludedLicense, entry.declaredLicense).firstOrNull { !it.isNullOrBlank() && it != "NOASSERTION" },
            ecosystem = entry.references.firstNotNullOfOrNull { Ecosystem.ofAddress(it.locator) },
            isDirect = entry.id in direct,
        )
    }.sortedWith(compareBy({ !it.isDirect }, { it.name.lowercase() }))
}
