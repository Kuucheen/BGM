package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A set of security features that is applied to repositories. Every feature is "enabled", "disabled" or "not_set". */
@Serializable
data class SecurityConfiguration(
    val id: Long,
    val name: String,
    val description: String = "",
    val targetType: String = "",
    val enforcement: String = "",
    val dependencyGraph: String = "",
    val dependabotAlerts: String = "",
    val dependabotSecurityUpdates: String = "",
    val codeScanningDefaultSetup: String = "",
    val secretScanning: String = "",
    val secretScanningPushProtection: String = "",
    val privateVulnerabilityReporting: String = "",
) {
    val enabledFeatures: List<String>
        get() = listOf(
            "Dependency graph" to dependencyGraph,
            "Dependabot alerts" to dependabotAlerts,
            "Dependabot security updates" to dependabotSecurityUpdates,
            "Code scanning" to codeScanningDefaultSetup,
            "Secret scanning" to secretScanning,
            "Push protection" to secretScanningPushProtection,
            "Private vulnerability reporting" to privateVulnerabilityReporting,
        ).filter { it.second == "enabled" }.map { it.first }
}

@Serializable
private data class DefaultConfiguration(val defaultForNewRepos: String, val configuration: SecurityConfiguration)

/** [defaults] says for which new repositories a configuration is used, by its id. */
@Immutable
data class CodeSecurity(val requiresTwoFactor: Boolean?, val configurations: List<SecurityConfiguration>, val defaults: Map<Long, String>)

class CodeSecurityModel(org: String, github: GitHubClient) : ScreenModel() {
    val security: Loader<CodeSecurity> = freshLoader {
        val path = "/orgs/$org/code-security/configurations"
        CodeSecurity(
            requiresTwoFactor = OrgOptions(github.get("/orgs/$org")).isOn("two_factor_requirement_enabled"),
            configurations = github.get(path, "per_page" to 100),
            defaults = github.get<List<DefaultConfiguration>>("$path/defaults").associate { it.configuration.id to it.defaultForNewRepos },
        )
    }
}

@Composable
internal fun CodeSecuritySettings(org: String, model: CodeSecurityModel = koinViewModel { parametersOf(org) }) {
    OrgSettingsPage(org, OrgSettingsSection.CodeSecurity, model) {
        LoadContent(model.security, placeholder = { CardsPlaceholder() }) { security ->
            SettingsColumn {
                if (security.requiresTwoFactor != null) {
                    SettingsCard("Authentication") {
                        WebsiteRow(
                            if (security.requiresTwoFactor) "Two-factor authentication is required" else "Two-factor authentication is optional",
                            org,
                            "security",
                            "Can only be changed on the web",
                        )
                    }
                }
                val description = "Sets of features that can be applied to repositories. Edit and apply them on the web."
                SettingsCard("Security configurations", security.configurations, description) {
                    ConfigurationRow(it, security.defaults[it.id])
                }
            }
        }
    }
}

@Composable
private fun ConfigurationRow(configuration: SecurityConfiguration, default: String?) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
        Text(configuration.name, style = PrimerTheme.typography.titleSmall)
        if (configuration.description.isNotBlank()) MutedText(configuration.description)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (default) {
                null -> Unit
                "public" -> Label("Default for new public repositories", variant = LabelVariant.Success)
                "private_and_internal" -> Label("Default for new private repositories", variant = LabelVariant.Success)
                else -> Label("Default for new repositories", variant = LabelVariant.Success)
            }
            if (configuration.targetType == "global") Label("GitHub recommended", variant = LabelVariant.Accent)
            if (configuration.enforcement == "enforced") Label("Enforced", variant = LabelVariant.Muted)
        }
        MutedText(configuration.enabledFeatures.joinToString(" · ").ifEmpty { "No features enabled" })
    }
}
