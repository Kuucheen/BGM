package io.github.kuucheen.bettergithub.feature.reposettings.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.CardScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChange
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChangeDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.WebsiteRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val querySuites = listOf(
    Choice("default", "Default", "Queries with few false alarms"),
    Choice("extended", "Extended", "More queries, of lower severity and precision"),
)

/** Something about to be turned off, which makes the repository less safe. */
private data class TurningOff(val title: String, val onConfirm: () -> Unit)

@Composable
fun CodeSecurityScreen(repo: RepoId, model: CodeSecurityModel = koinViewModel { parametersOf(repo) }) {
    val running by model.running.collectAsStateWithLifecycle()
    var turningOff by remember { mutableStateOf<TurningOff?>(null) }
    var paid by remember { mutableStateOf<RiskyChange?>(null) }
    RiskyChangeDialog(paid) { paid = null }
    // These are free in public repositories only.
    fun enablePaid(title: String, isPublic: Boolean, enable: () -> Unit) {
        if (isPublic) enable() else paid = RiskyChange(
            "Enable $title", "In repositories that aren't public this can cost money for every person who commits, depending on your plan.", "Enable",
            enable,
        )
    }

    fun CardScope.feature(title: String, description: String, on: Boolean, enabled: Boolean, set: (Boolean) -> Unit) = row {
        SwitchRow(
            title, on, { if (it) set(true) else turningOff = TurningOff(title) { set(false) } }, description = description,
            enabled = enabled,
        )
    }

    SettingsPage("Advanced Security", repo, SettingsSection.CodeSecurity.path, model) {
        LoadContent(model.security, placeholder = { CardsPlaceholder() }) { security ->
            val editable = security.configuration?.isEnforced != true
            SettingsColumn {
                security.configuration?.configuration?.name?.let { name ->
                    Banner(
                        if (editable) {
                            "The organization applied the configuration \"$name\". Changing a setting detaches this repository from it."
                        } else {
                            "The organization enforces the configuration \"$name\", so its settings can't be changed here."
                        },
                    )
                }
                if (security.privateReporting != null) {
                    SettingsCard {
                        feature(
                            "Private vulnerability reporting",
                            "Allow your community to privately report potential security vulnerabilities to maintainers and repository " +
                                "owners.",
                            security.privateReporting, editable, model::setPrivateReporting,
                        )
                    }
                }
                SettingsCard("Dependabot", "Keep your dependencies secure and up-to-date.") {
                    feature(
                        "Dependabot alerts",
                        "Receive alerts for vulnerabilities that affect your dependencies and manually generate Dependabot pull " +
                            "requests to resolve them.",
                        security.dependabotAlerts, editable, model::setAlerts,
                    )
                    security.securityUpdates?.let { updates ->
                        val description = "Dependabot opens pull requests automatically to resolve alerts that have a patch available."
                        feature(
                            "Dependabot security updates",
                            if (updates.paused) "$description Currently paused, because nobody merged them for a while." else description,
                            updates.enabled, editable && security.dependabotAlerts, model::setSecurityUpdates,
                        )
                    }
                    row { WebsiteRow("Dependency graph, grouped and version updates", repo, SettingsSection.CodeSecurity.path) }
                }
                security.codeScanning?.let { setup ->
                    SettingsCard("Code scanning", "Automatically detect common vulnerabilities and coding errors.") {
                        val languages = setup.languages.joinToString().ifEmpty { "the languages of this repository" }
                        val changeable = editable && CodeSecurityModel.SCANNING !in running
                        feature(
                            "CodeQL default setup", "Analyzes $languages on every push and once a week.", setup.isConfigured, changeable,
                        ) {
                            if (it) enablePaid("CodeQL default setup", security.isPublic) { model.setCodeScanning(setup, true) } else {
                                model.setCodeScanning(setup, false)
                            }
                        }
                        if (setup.isConfigured) {
                            row {
                                ChoiceRow(
                                    "Query suite", querySuites, setup.querySuite ?: "default", { model.setCodeScanning(setup, true, it) },
                                    changeable,
                                )
                            }
                        }
                    }
                }
                SecretFeatures(repo, security, editable, running) { feature, on ->
                    when {
                        !on -> turningOff = TurningOff(feature.title) { model.setSecretFeature(feature, false) }
                        feature == SecretFeature.Scanning -> enablePaid(feature.title, security.isPublic) { model.setSecretFeature(feature, true) }
                        else -> model.setSecretFeature(feature, true)
                    }
                }
            }
        }
    }
    turningOff?.let { feature ->
        ConfirmDialog(
            "Disable ${feature.title}", "Problems in $repo that it would find or prevent will go unnoticed.", "Disable", feature.onConfirm,
            { turningOff = null }, danger = true,
        )
    }
}

@Composable
private fun SecretFeatures(
    repo: RepoId,
    security: CodeSecurity,
    editable: Boolean,
    running: Set<String>,
    onChange: (SecretFeature, on: Boolean) -> Unit,
) {
    val offered = SecretFeature.entries.filter { it.status(security.analysis) != null }
    val scans = security.analysis.secretScanning?.isOn == true
    SettingsCard(
        "Secrets",
        if (offered.isEmpty()) "The plan of this repository doesn't include secret scanning, or it is managed elsewhere." else null,
    ) {
        offered.forEach { feature ->
            row {
                SwitchRow(
                    feature.title, feature.status(security.analysis)?.isOn == true,
                    { onChange(feature, it) },
                    description = feature.description,
                    enabled = editable && feature.api !in running && (scans || feature == SecretFeature.Scanning),
                )
            }
        }
        if (offered.isEmpty()) row {
            WebsiteRow(
                "Secret Protection on the web", repo, SettingsSection.CodeSecurity.path, icon = Octicons.ShieldLock16,
            )
        }
    }
}
