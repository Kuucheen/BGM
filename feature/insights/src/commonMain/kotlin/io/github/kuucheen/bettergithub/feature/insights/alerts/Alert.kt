package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlin.time.Instant

@Serializable
internal enum class Severity(val title: String, val label: LabelVariant) {
    @SerialName("critical") Critical("Critical", LabelVariant.Danger),
    @SerialName("high") High("High", LabelVariant.Severe),
    @SerialName("medium") Medium("Moderate", LabelVariant.Attention),
    @SerialName("low") Low("Low", LabelVariant.Muted);

    val value: String get() = name.lowercase()
}

/** A way to close an alert without fixing it. [value] is what the API expects. */
internal class ClosingReason(val value: String, val title: String, val description: String)

/** The three kinds of alerts and what is different about them. [path] is the same in the API and on the website. */
internal enum class AlertKind(
    val title: String,
    val path: String,
    val icon: ImageVector,
    val closeTitle: String,
    val closedState: String,
    val reasonField: String,
    val commentField: String,
    val reasons: List<ClosingReason>,
) {
    Dependabot(
        "Dependabot alerts", "dependabot", Octicons.Dependabot16, "Dismiss alert", "dismissed", "dismissed_reason", "dismissed_comment",
        listOf(
            ClosingReason("fix_started", "A fix has already been started", "Somebody is working on it"),
            ClosingReason("no_bandwidth", "No bandwidth to fix this", "There is no time for it now"),
            ClosingReason("tolerable_risk", "Risk is tolerable to this project", "The vulnerability does no harm here"),
            ClosingReason("inaccurate", "This alert is inaccurate or incorrect", "The vulnerability doesn't exist"),
            ClosingReason("not_used", "Vulnerable code is not actually used", "The affected part is never called"),
        ),
    ),
    CodeScanning(
        "Code scanning", "code-scanning", Octicons.Codescan16, "Dismiss alert", "dismissed", "dismissed_reason", "dismissed_comment",
        listOf(
            ClosingReason("false positive", "False positive", "This alert is not valid"),
            ClosingReason("used in tests", "Used in tests", "This alert is not in production code"),
            ClosingReason("won't fix", "Won't fix", "This alert is not relevant"),
            ClosingReason("mitigated", "Mitigated", "Something else keeps it from being exploited"),
        ),
    ),
    SecretScanning(
        "Secret scanning", "secret-scanning", Octicons.Key16, "Close alert", "resolved", "resolution", "resolution_comment",
        listOf(
            ClosingReason("revoked", "Revoked", "This secret has been revoked"),
            ClosingReason("used_in_tests", "Used in tests", "This secret is not in production code"),
            ClosingReason("false_positive", "False positive", "This alert is not valid"),
            ClosingReason("wont_fix", "Won't fix", "This alert is not relevant"),
        ),
    );

    val webPath: String get() = "security/$path"

    fun reasonTitle(value: String?): String? = reasons.firstOrNull { it.value == value }?.title ?: value?.inWords()
}

/** `auto_dismissed` becomes `Auto dismissed`. */
internal fun String.inWords(): String = replace('_', ' ').replaceFirstChar(Char::uppercase)

/** Who closed an alert, when and why. */
internal data class Closing(val by: Person?, val at: Instant?, val reason: String?, val comment: String?)

@Serializable
internal data class Person(val login: String, val avatarUrl: String? = null)

/** What the three kinds of alerts have in common. */
internal sealed interface Alert {
    val number: Int
    val state: String
    val htmlUrl: String
    val createdAt: Instant
    val title: String
    val severity: Severity?
    val closing: Closing?

    /** The line below the title in the list, without the time. */
    val origin: String

    val isOpen: Boolean get() = state == "open"

    /** Fixed alerts can't be opened again; GitHub decides that by itself. */
    val isDismissed: Boolean get() = state == "dismissed" || state == "resolved"
    val stateTitle: String get() = if (state == "resolved") "Closed" else state.inWords()
}

@Serializable
internal data class DependabotAlert(
    override val number: Int,
    override val state: String,
    override val htmlUrl: String,
    override val createdAt: Instant,
    val dependency: Dependency,
    val securityAdvisory: Advisory,
    val securityVulnerability: Vulnerability,
    val dismissedBy: Person? = null,
    val dismissedAt: Instant? = null,
    val dismissedReason: String? = null,
    val dismissedComment: String? = null,
    val fixedAt: Instant? = null,
) : Alert {
    override val title get() = securityAdvisory.summary
    override val severity get() = securityVulnerability.severity
    override val origin get() = listOfNotNull(dependency.`package`?.name, dependency.manifestPath).joinToString(" · ")
    override val closing get() = if (state == "dismissed") Closing(dismissedBy, dismissedAt, dismissedReason, dismissedComment) else null

    @Serializable
    data class Dependency(
        val `package`: Package? = null, val manifestPath: String? = null, val scope: String? = null, val relationship: String? = null,
    )

    @Serializable
    data class Package(val ecosystem: String, val name: String)

    @Serializable
    data class Vulnerability(
        val `package`: Package,
        val severity: Severity? = null,
        val vulnerableVersionRange: String? = null,
        val firstPatchedVersion: Version? = null,
    )

    @Serializable
    data class Version(val identifier: String)

    @Serializable
    data class Advisory(
        val ghsaId: String,
        val cveId: String? = null,
        val summary: String,
        val description: String = "",
        val cvss: Cvss? = null,
        val cvssSeverities: CvssSeverities? = null,
        val epss: Epss? = null,
        val cwes: List<Cwe> = emptyList(),
        val references: List<Reference> = emptyList(),
    )

    /** The chance that somebody exploits the vulnerability within 30 days, and how many others have a smaller one. */
    @Serializable
    data class Epss(val percentage: Double, val percentile: Double)

    @Serializable
    data class Reference(val url: String)
}

@Serializable
internal data class CodeScanningAlert(
    override val number: Int,
    override val state: String,
    override val htmlUrl: String,
    override val createdAt: Instant,
    val rule: Rule,
    val tool: Tool,
    val mostRecentInstance: Instance? = null,
    val dismissedBy: Person? = null,
    val dismissedAt: Instant? = null,
    val dismissedReason: String? = null,
    val dismissedComment: String? = null,
    val fixedAt: Instant? = null,
) : Alert {
    override val title get() = rule.description?.ifBlank { null } ?: rule.name ?: rule.id ?: "Alert #$number"
    override val severity get() = rule.securitySeverityLevel
    override val origin get() = listOfNotNull(tool.name, mostRecentInstance?.location?.text).joinToString(" · ")
    override val closing get() = if (state == "dismissed") Closing(dismissedBy, dismissedAt, dismissedReason, dismissedComment) else null

    /** [severity] is `error`, `warning` or `note`. Only rules about security have a [securitySeverityLevel]. */
    @Serializable
    data class Rule(
        val id: String? = null,
        val name: String? = null,
        val severity: String? = null,
        val securitySeverityLevel: Severity? = null,
        val description: String? = null,
        val fullDescription: String? = null,
        val tags: List<String>? = null,
        val help: String? = null,
    )

    @Serializable
    data class Tool(val name: String? = null, val version: String? = null)

    @Serializable
    data class Instance(
        val ref: String? = null,
        val commitSha: String? = null,
        val message: Message? = null,
        val location: Location? = null,
        val classifications: List<String?>? = null,
    ) {
        val branch: String? get() = ref?.removePrefix("refs/heads/")
    }

    @Serializable
    data class Message(val text: String? = null)

    @Serializable
    data class Location(val path: String? = null, val startLine: Int? = null, val endLine: Int? = null) {
        val text: String? get() = path?.let { if (startLine != null) "$it:$startLine" else it }
    }
}

/**
 * The app asks GitHub to leave out the secret itself, since responses are kept on the device.
 * It is only shown on the website.
 */
@Serializable
internal data class SecretScanningAlert(
    override val number: Int,
    override val state: String,
    override val htmlUrl: String,
    override val createdAt: Instant,
    val secretType: String? = null,
    val secretTypeDisplayName: String? = null,
    val validity: String? = null,
    val publiclyLeaked: Boolean? = null,
    val multiRepo: Boolean? = null,
    val pushProtectionBypassed: Boolean? = null,
    val pushProtectionBypassedBy: Person? = null,
    val pushProtectionBypassedAt: Instant? = null,
    val resolution: String? = null,
    val resolvedBy: Person? = null,
    val resolvedAt: Instant? = null,
    val resolutionComment: String? = null,
) : Alert {
    override val title get() = secretTypeDisplayName ?: secretType ?: "Secret"
    override val severity: Severity? get() = null
    override val origin get() = listOfNotNull(
        when (validity) {
            "active" -> "Active secret"
            "inactive" -> "Inactive secret"
            else -> null
        },
        "Public leak".takeIf { publiclyLeaked == true },
    ).joinToString(" · ")
    override val closing get() = if (state == "resolved") Closing(resolvedBy, resolvedAt, resolution, resolutionComment) else null
}

/** Where a secret was found. [details] has other fields for every [type]. */
@Serializable
internal data class SecretLocation(val type: String, val details: Map<String, JsonElement> = emptyMap())

@Serializable
internal data class Cwe(val cweId: String, val name: String? = null)

@Serializable
internal data class Cvss(val vectorString: String? = null, val score: Double? = null)

@Serializable
internal data class CvssSeverities(val cvssV3: Cvss? = null, val cvssV4: Cvss? = null) {
    /** The newest version that was actually rated. */
    val best: Cvss? get() = listOfNotNull(cvssV4, cvssV3).firstOrNull { it.vectorString != null && (it.score ?: 0.0) > 0 }
}
