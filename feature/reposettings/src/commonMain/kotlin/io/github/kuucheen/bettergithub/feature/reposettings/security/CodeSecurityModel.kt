package io.github.kuucheen.bettergithub.feature.reposettings.security

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

@Serializable
data class Enablement(val enabled: Boolean = false, val paused: Boolean = false)

@Serializable
data class FeatureStatus(val status: String? = null) {
    val isOn: Boolean get() = status == "enabled"
}

/** Features are missing from the answer when the plan of the repository doesn't include them. */
@Serializable
data class SecurityAndAnalysis(
    val secretScanning: FeatureStatus? = null,
    val secretScanningPushProtection: FeatureStatus? = null,
    val secretScanningNonProviderPatterns: FeatureStatus? = null,
    val secretScanningValidityChecks: FeatureStatus? = null,
    val secretScanningAiDetection: FeatureStatus? = null,
)

@Serializable
data class RepositorySecurity(val visibility: String, val securityAndAnalysis: SecurityAndAnalysis? = null)

@Serializable
data class CodeScanningSetup(
    val state: String? = null,
    val languages: List<String> = emptyList(),
    val querySuite: String? = null,
    val schedule: String? = null,
) {
    val isConfigured: Boolean get() = state == "configured"
}

@Serializable
data class ConfigurationName(val name: String? = null)

@Serializable
data class AppliedConfiguration(val status: String? = null, val configuration: ConfigurationName? = null) {
    val isEnforced: Boolean get() = status == "enforced" || status == "enterprise_enforced"
}

/** Null stands for features that don't exist for the repository or that the user may not see. */
data class CodeSecurity(
    val dependabotAlerts: Boolean,
    val securityUpdates: Enablement?,
    val privateReporting: Boolean?,
    val analysis: SecurityAndAnalysis,
    val codeScanning: CodeScanningSetup?,
    val configuration: AppliedConfiguration?,
    val isPublic: Boolean = false,
)

/** A feature of secret scanning, by its name in the API. */
enum class SecretFeature(val api: String, val title: String, val description: String, val status: (SecurityAndAnalysis) -> FeatureStatus?) {
    Scanning("secret_scanning", "Secret Protection", "Get alerts when secrets are found in this repository.", { it.secretScanning }),
    PushProtection(
        "secret_scanning_push_protection", "Push protection", "Block commits that contain supported secrets.",
        { it.secretScanningPushProtection },
    ),
    Validity(
        "secret_scanning_validity_checks", "Validity checks", "Verify if a secret is still active by sending it to its provider.",
        { it.secretScanningValidityChecks },
    ),
    OtherPatterns(
        "secret_scanning_non_provider_patterns", "Non-provider patterns",
        "Scan for generic secrets such as private keys and connection strings.",
        { it.secretScanningNonProviderPatterns },
    ),
    AiDetection(
        "secret_scanning_ai_detection", "Copilot secret scanning", "Scan for passwords using AI.", { it.secretScanningAiDetection },
    ),
}

class CodeSecurityModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo"

    val security: Loader<CodeSecurity> = freshLoader {
        coroutineScope {
            val repository = async { github.get<RepositorySecurity>(path) }
            val alerts = async { github.check("$path/vulnerability-alerts") }
            val updates = async { optional { github.get<Enablement>("$path/automated-security-fixes") } }
            val reporting = async { optional { github.get<Enablement>("$path/private-vulnerability-reporting") } }
            val scanning = async { optional { github.get<CodeScanningSetup>("$path/code-scanning/default-setup") } }
            val configuration = async { optional { github.get<AppliedConfiguration>("$path/code-security-configuration") } }
            CodeSecurity(
                dependabotAlerts = alerts.await(),
                securityUpdates = updates.await(),
                privateReporting = reporting.await()?.enabled.takeIf { repository.await().visibility == "public" },
                analysis = repository.await().securityAndAnalysis ?: SecurityAndAnalysis(),
                codeScanning = scanning.await(),
                configuration = configuration.await(),
                isPublic = repository.await().visibility == "public",
            )
        }
    }

    /** Security updates need alerts, so GitHub turns them off too. */
    fun setAlerts(on: Boolean) {
        val updates = security.state.value.valueOrNull?.securityUpdates
        security.change(
            "alerts", !on to updates, on to if (on) updates else updates?.copy(enabled = false),
            { (alerts, updates) -> copy(dependabotAlerts = alerts, securityUpdates = updates) },
        ) { switch("vulnerability-alerts", on) }
    }

    fun setSecurityUpdates(on: Boolean) =
        security.change("updates", !on, on, { copy(securityUpdates = Enablement(it)) }) { switch("automated-security-fixes", on) }

    fun setPrivateReporting(on: Boolean) =
        security.change("reporting", !on, on, { copy(privateReporting = it) }) { switch("private-vulnerability-reporting", on) }

    /** Turning scanning on or off changes what the other features can do, so everything is loaded again. */
    fun setSecretFeature(feature: SecretFeature, on: Boolean) {
        action(feature.api) {
            val status = jsonBody("status" to if (on) "enabled" else "disabled")
            github.patch<Unit>(path, jsonBody("security_and_analysis" to jsonBody(feature.api to status)))
            security.reload()
            val analysis = security.state.value.valueOrNull?.analysis
            if (analysis != null && feature.status(analysis)?.isOn != on) {
                showMessage("GitHub did not change this. Its website may tell why.")
            }
        }
    }

    fun setCodeScanning(old: CodeScanningSetup, on: Boolean, suite: String? = null) = security.change(
        SCANNING, old, old.copy(state = if (on) "configured" else "not-configured", querySuite = suite ?: old.querySuite),
        { copy(codeScanning = it) },
    ) {
        github.patch<Unit>(
            "$path/code-scanning/default-setup", jsonBody("state" to if (on) "configured" else "not-configured", "query_suite" to suite),
        )
        showMessage(if (on) "CodeQL is being set up. The first analysis can take a while." else "Default setup is turned off.")
    }

    private suspend fun switch(name: String, on: Boolean) = if (on) github.put<Unit>("$path/$name") else github.delete("$path/$name")

    companion object {
        const val SCANNING = "scanning"
    }
}
