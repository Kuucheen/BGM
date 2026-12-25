package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.advisories.CvssBox
import io.github.kuucheen.bettergithub.feature.insights.advisories.WeaknessBox
import io.github.kuucheen.bettergithub.feature.insights.shared.Fact
import io.github.kuucheen.bettergithub.feature.insights.shared.FactBox
import io.github.kuucheen.bettergithub.feature.insights.shared.Markdown
import io.github.kuucheen.bettergithub.feature.insights.shared.Section
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.roundToInt

@Composable
internal fun DependabotDetails(repo: RepoId, alert: DependabotAlert) {
    val navigator = LocalNavigator.current
    val advisory = alert.securityAdvisory
    val vulnerability = alert.securityVulnerability
    val name = vulnerability.`package`.name
    val patched = vulnerability.firstPatchedVersion?.identifier
    if (alert.isOpen) {
        if (patched != null) {
            Banner("Upgrade $name to version $patched or later.", variant = BannerVariant.Success, icon = Octicons.ShieldCheck16)
        } else {
            Banner("There is no patched version of $name yet.", variant = BannerVariant.Warning)
        }
    }
    FactBox(
        name,
        listOfNotNull(
            Fact("Ecosystem", vulnerability.`package`.ecosystem),
            vulnerability.vulnerableVersionRange?.let { Fact("Affected versions", it, monospace = true) },
            Fact("Patched version", patched ?: "None", monospace = patched != null),
            alert.dependency.manifestPath?.let { path -> Fact("Detected in", path) { navigator.navigate(Route.File(repo, path = path)) } },
            alert.dependency.scope?.let { Fact("Scope", it.inWords()) },
            alert.dependency.relationship?.takeIf { it in setOf("direct", "transitive") }?.let { Fact("Relationship", it.inWords()) },
            alert.fixedAt?.let { Fact("Fixed", it.relativeTime()) },
        ),
    )
    if (advisory.description.isNotBlank()) Markdown(advisory.description, repo)
    (advisory.cvssSeverities?.best ?: advisory.cvss)?.let { CvssBox(it) }
    WeaknessBox(advisory.cwes)
    FactBox(
        "More information",
        listOfNotNull(
            Fact("GHSA ID", advisory.ghsaId) { navigator.openInBrowser("https://github.com/advisories/${advisory.ghsaId}") },
            advisory.cveId?.let { Fact("CVE ID", it) },
            advisory.epss?.let {
                Fact("EPSS score", "${percent(it.percentage)}, higher than ${percent(it.percentile)} of all vulnerabilities")
            },
        ) + advisory.references.take(MAX_REFERENCES).map { reference ->
            Fact("Reference", reference.url.removePrefix("https://")) { navigator.openUrl(reference.url) }
        },
    )
}

private const val MAX_REFERENCES = 8

/** `0.0423` becomes `4.2%`. */
internal fun percent(fraction: Double): String {
    val tenths = (fraction * 1000).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10}%" else "${tenths / 10}.${tenths % 10}%"
}

@Composable
internal fun CodeScanningDetails(repo: RepoId, alert: CodeScanningAlert) {
    val navigator = LocalNavigator.current
    val instance = alert.mostRecentInstance
    instance?.message?.text?.let { Text(it) }
    FactBox(
        "Location",
        listOfNotNull(
            instance?.location?.let { location ->
                val path = location.path ?: return@let null
                // Lines move, so the file has to be shown as it was when it was analyzed.
                val file = Route.File(repo, instance.commitSha ?: instance.branch, path, location.startLine, location.endLine)
                Fact("File", location.text.orEmpty()) { navigator.navigate(file) }
            },
            instance?.branch?.let { Fact("Branch", it, monospace = true) },
            instance?.commitSha?.let { sha ->
                Fact("Commit", sha.take(7), monospace = true) { navigator.navigate(Route.Commit(repo, sha)) }
            },
            instance?.classifications?.filterNotNull()?.ifEmpty { null }?.let { Fact("Kind of code", it.joinToString().inWords()) },
        ),
    )
    FactBox(
        "Rule",
        listOfNotNull(
            alert.tool.name?.let { Fact("Tool", listOfNotNull(it, alert.tool.version).joinToString(" ")) },
            alert.rule.id?.let { Fact("Rule ID", it, monospace = true) },
            alert.rule.severity?.takeIf { it != "none" }?.let { Fact("Level", it.inWords()) },
            alert.rule.tags.orEmpty().joinToString().ifEmpty { null }?.let { Fact("Tags", it) },
            alert.fixedAt?.let { Fact("Fixed", it.relativeTime()) },
        ),
    )
    val help = alert.rule.help?.ifBlank { null } ?: alert.rule.fullDescription?.takeIf { it != alert.title && it.isNotBlank() }
    if (help != null) Markdown(help, repo)
}

@Composable
internal fun SecretScanningDetails(repo: RepoId, alert: SecretScanningAlert, model: AlertsModel) {
    val navigator = LocalNavigator.current
    val locations by model.locations(alert.number).state.collectAsStateWithLifecycle()
    if (alert.isOpen) {
        Section("What to do now") {
            Text(
                "Replace the secret wherever it is used and revoke it at its provider. " +
                    "Removing it from the code is not enough, because it stays in the history.",
            )
        }
    }
    FactBox(
        "Secret",
        listOfNotNull(
            Fact("Type", alert.title),
            when (alert.validity) {
                "active" -> Fact("Validity", "Active: it still works")
                "inactive" -> Fact("Validity", "Inactive: it no longer works")
                else -> Fact("Validity", "Unknown")
            },
            Fact(
                "Public leak", if (alert.publiclyLeaked == true) "Also found in public code" else "Not found in public code",
            ).takeIf { alert.publiclyLeaked != null },
            Fact("Other repositories", "Also found in others you own").takeIf { alert.multiRepo == true },
            alert.pushProtectionBypassedBy?.let { person ->
                Fact("Push protection", "Bypassed by ${person.login} ${alert.pushProtectionBypassedAt?.relativeTime().orEmpty()}".trim())
            },
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "The secret itself is only shown on the website.",
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
        )
        Button(
            "Show in browser", { navigator.openInBrowser(alert.htmlUrl) }, size = ButtonSize.Small, trailingIcon = Octicons.LinkExternal16,
        )
    }
    val found = locations.valueOrNull.orEmpty()
    FactBox(
        if (found.size == 1) "Detected in 1 location" else "Detected in ${found.size} locations",
        found.map { location ->
            Fact(location.title, location.place) {
                location.file(repo)?.let(navigator::navigate) ?: location.text("html_url")?.let(navigator::openUrl)
            }
        },
    )
}

internal fun SecretLocation.text(key: String): String? = (details[key] as? JsonPrimitive)?.contentOrNull

internal val SecretLocation.title: String get() = type.inWords()

/** The numbers are sent with decimals. */
private fun JsonElement?.line(): Int? = (this as? JsonPrimitive)?.doubleOrNull?.toInt()

internal val SecretLocation.place: String
    get() = text("path")?.let { path -> details["start_line"].line()?.let { "$path:$it" } ?: path }
        ?: text("html_url")?.substringAfter("://")?.substringAfter('/')
        ?: "Not visible"

/** Secrets in commits open the file as it was in that commit. */
internal fun SecretLocation.file(repo: RepoId): Route? {
    if (type != "commit") return null
    return Route.File(
        repo, text("commit_sha") ?: return null, text("path") ?: return null, details["start_line"].line(), details["end_line"].line(),
    )
}
