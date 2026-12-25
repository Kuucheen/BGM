package io.github.kuucheen.bettergithub.feature.insights.advisories

import io.github.kuucheen.bettergithub.feature.insights.alerts.Cvss
import io.github.kuucheen.bettergithub.feature.insights.alerts.CvssSeverities
import io.github.kuucheen.bettergithub.feature.insights.alerts.Cwe
import io.github.kuucheen.bettergithub.feature.insights.alerts.Person
import io.github.kuucheen.bettergithub.feature.insights.alerts.Severity
import io.github.kuucheen.bettergithub.feature.insights.alerts.inWords
import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant

@Serializable
internal enum class AdvisoryState(val title: String) {
    @SerialName("published") Published("Published"),
    @SerialName("triage") Triage("Triage"),
    @SerialName("draft") Draft("Draft"),
    @SerialName("closed") Closed("Closed"),
    @SerialName("withdrawn") Withdrawn("Withdrawn"),
}

@Serializable
internal data class Advisory(
    val ghsaId: String,
    val cveId: String? = null,
    val htmlUrl: String,
    val summary: String,
    val description: String? = null,
    val severity: Severity? = null,
    val author: Person? = null,
    val publisher: Person? = null,
    val state: AdvisoryState,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val publishedAt: Instant? = null,
    val vulnerabilities: List<Product>? = null,
    val cvss: Cvss? = null,
    val cvssSeverities: CvssSeverities? = null,
    val cwes: List<Cwe>? = null,
    val creditsDetailed: List<Credit>? = null,
    val collaboratingUsers: List<Person>? = null,
) {
    /** Published advisories show who published them, all others who wrote them. */
    val origin: Pair<Person?, Instant?> get() = if (publishedAt != null) (publisher ?: author) to publishedAt else author to createdAt

    @Serializable
    data class Product(
        val `package`: Package? = null,
        val vulnerableVersionRange: String? = null,
        val patchedVersions: String? = null,
        val vulnerableFunctions: List<String>? = null,
    )

    @Serializable
    data class Package(val ecosystem: String? = null, val name: String? = null)

    @Serializable
    data class Credit(val user: Person, val type: String, val state: String) {
        val role: String get() = type.inWords()
    }
}

@Serializable
internal data class AdvisoryComment(val id: Long, val body: String, val user: Person? = null, val createdAt: Instant)

/** What people fill in to report a vulnerability or to write an advisory. */
internal data class AdvisoryForm(
    val summary: String = "",
    val description: String = TEMPLATE,
    val severity: Severity? = null,
    val cvssVector: String = "",
    val products: List<ProductForm> = listOf(ProductForm()),
) {
    val hasChanges: Boolean get() = this != AdvisoryForm()
    val isComplete: Boolean get() = summary.isNotBlank() && description.isNotBlank() && description != TEMPLATE

    /** GitHub takes either a CVSS vector or a severity. Drafts need the list of products even when it is empty. */
    fun toJson(isDraft: Boolean): JsonObject {
        val vector = cvssVector.trim().ifEmpty { null }
        val filled = products.filter { it.isFilled }.map { it.toJson() }
        return jsonBody(
            "summary" to summary.trim(),
            "description" to description.trim(),
            "severity" to severity?.value.takeIf { vector == null },
            "cvss_vector_string" to vector,
            "vulnerabilities" to filled.takeIf { isDraft || it.isNotEmpty() },
        )
    }

    companion object {
        /** The outline github.com suggests. */
        val TEMPLATE = """
            ### Summary
            _Short summary of the problem. Make the impact and severity as clear as possible._

            ### Details
            _Give all details on the vulnerability. Pointing to the incriminated source code is very helpful for the maintainer._

            ### PoC
            _Complete instructions, including specific configuration details, to reproduce the vulnerability._

            ### Impact
            _What kind of vulnerability is it? Who is impacted?_
        """.trimIndent()
    }
}

/** One affected package. The version ranges look like `>= 1.0, < 2.3`. */
internal data class ProductForm(
    val ecosystem: String = "other", val name: String = "", val affected: String = "", val patched: String = "",
) {
    val isFilled: Boolean get() = name.isNotBlank() || affected.isNotBlank() || patched.isNotBlank()

    fun toJson(): JsonObject = jsonBody(
        "package" to jsonBody("ecosystem" to ecosystem, "name" to name.trim().ifEmpty { null }),
        "vulnerable_version_range" to affected.trim().ifEmpty { null },
        "patched_versions" to patched.trim().ifEmpty { null },
    )
}

/** The names of the API and how github.com shows them. */
internal val ADVISORY_ECOSYSTEMS = listOf(
    "actions" to "GitHub Actions", "composer" to "Composer", "erlang" to "Erlang", "go" to "Go", "maven" to "Maven", "npm" to "npm",
    "nuget" to "NuGet", "pip" to "pip", "pub" to "Pub", "rubygems" to "RubyGems", "rust" to "Rust", "swift" to "Swift", "other" to "Other",
)

internal fun ecosystemTitle(value: String?): String = ADVISORY_ECOSYSTEMS.firstOrNull { it.first == value }?.second ?: value ?: "Other"
