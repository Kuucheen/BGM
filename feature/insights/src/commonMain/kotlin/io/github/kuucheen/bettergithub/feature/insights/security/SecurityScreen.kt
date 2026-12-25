package io.github.kuucheen.bettergithub.feature.insights.security

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.insights.advisories.AdvisoriesPage
import io.github.kuucheen.bettergithub.feature.insights.advisories.ReportPage
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertKind
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertPage
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertsPage
import io.github.kuucheen.bettergithub.feature.insights.alerts.Unavailable
import io.github.kuucheen.bettergithub.feature.insights.alerts.purpose
import io.github.kuucheen.bettergithub.feature.insights.shared.PageHost
import io.github.kuucheen.bettergithub.feature.insights.shared.RepoPage
import io.github.kuucheen.bettergithub.feature.insights.shared.rememberPageStack
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The pages of the Security tab. An advisory has a route of its own, because links lead to it. */
@Serializable
internal sealed interface SecurityPage {
    @Serializable data object Overview : SecurityPage
    @Serializable data object Policy : SecurityPage
    @Serializable data object Advisories : SecurityPage

    /** The form for a private report, or for an advisory written by the maintainers themselves. */
    @Serializable data class Report(val isDraft: Boolean) : SecurityPage
    @Serializable data class Alerts(val kind: AlertKind) : SecurityPage
    @Serializable data class Alert(val kind: AlertKind, val number: Int) : SecurityPage
}

/** The page behind the part of an address that follows `security/`. */
internal fun securityPageOf(path: String): SecurityPage? {
    val (section, detail) = path.substringBefore('/') to path.substringAfter('/', "")
    val alerts = AlertKind.entries.find { it.webPath == "security/$section" }
    return when {
        alerts != null -> detail.toIntOrNull()?.let { SecurityPage.Alert(alerts, it) } ?: SecurityPage.Alerts(alerts)
        section == "policy" -> SecurityPage.Policy
        section == "advisories" -> if (detail == "new") SecurityPage.Report(isDraft = false) else SecurityPage.Advisories
        else -> null
    }
}

@Composable
internal fun SecurityScreen(repo: RepoId, page: String?, model: SecurityModel = koinViewModel(key = "security:$repo") { parametersOf(repo) }) {
    val stack = rememberPageStack(SecurityPage.Overview, page?.let(::securityPageOf))
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    ShowMessages(model)
    PageHost(stack) { page ->
        when (page) {
            SecurityPage.Overview -> SecurityOverviewPage(repo, model, stack::open)
            SecurityPage.Policy -> RepoPage(repo, "Security policy", "security/policy", stack::back) { PolicyPage(repo, canWrite, model) }
            SecurityPage.Advisories -> AdvisoriesPage(
                repo, onBack = stack::back, onDraft = { stack.open(SecurityPage.Report(isDraft = true)) },
            )
            is SecurityPage.Report -> ReportPage(repo, page.isDraft, stack::back)
            is SecurityPage.Alerts -> RepoPage(repo, page.kind.title, page.kind.webPath, stack::back) {
                AlertsPage(repo, page.kind, onOpen = { stack.open(SecurityPage.Alert(page.kind, it)) })
            }
            is SecurityPage.Alert -> RepoPage(repo, "Alert #${page.number}", "${page.kind.webPath}/${page.number}", stack::back) {
                AlertPage(repo, page.kind, page.number)
            }
        }
    }
}

@Composable
private fun SecurityOverviewPage(repo: RepoId, model: SecurityModel, onOpen: (SecurityPage) -> Unit) {
    val acceptsReports by model.acceptsReports.state.collectAsStateWithLifecycle()
    RepoScaffold(repo, RepoTab.Security) {
        LoadContent(model.overview) { overview ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                SectionHeader("Reporting")
                NavigationRow(
                    "Security policy", Octicons.Law16, { onOpen(SecurityPage.Policy) },
                    value = if (overview.policy != null) "Enabled" else "Not set up",
                )
                NavigationRow("Advisories", Octicons.ShieldLock16, { onOpen(SecurityPage.Advisories) })
                if (acceptsReports.valueOrNull == true) {
                    Text(
                        "Found a vulnerability? Tell the maintainers in private, so they can fix it before others learn about it.",
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        color = PrimerTheme.colors.foreground.muted,
                    )
                    Button(
                        "Report a vulnerability",
                        { onOpen(SecurityPage.Report(isDraft = false)) },
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        variant = ButtonVariant.Primary,
                    )
                }
                Divider()
                AlertOverview(repo, model, onOpen)
            }
        }
    }
}

@Composable
private fun AlertOverview(repo: RepoId, model: SecurityModel, onOpen: (SecurityPage) -> Unit) {
    val state by model.alerts.state.collectAsStateWithLifecycle()
    val statuses = state.valueOrNull ?: AlertKind.entries.map { AlertStatus(it) }
    // Alerts may have been closed on the pages that are opened from here.
    LaunchedEffect(Unit) { if (state is LoadState.Loaded) model.alerts.refresh() }
    SectionHeader("Vulnerability alerts")
    if (statuses.all { it.unavailable == Unavailable.NoAccess }) {
        return Text(
            "Only people who maintain $repo can see its alerts.",
            Modifier.padding(horizontal = 16.dp),
            color = PrimerTheme.colors.foreground.muted,
        )
    }
    statuses.forEach { status ->
        val isKnown = state is LoadState.Loaded && status.unavailable == null
        NavigationRow(
            status.kind.title,
            status.kind.icon,
            { onOpen(SecurityPage.Alerts(status.kind)) },
            count = status.count.takeIf { isKnown && !status.hasMore },
            value = when {
                status.unavailable != null -> status.unavailable.summary
                isKnown && status.hasMore -> "${status.count}+"
                else -> null
            },
        )
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        statuses.filter { it.unavailable == Unavailable.TurnedOff }.forEach {
            Text(
                it.kind.purpose,
                Modifier.padding(bottom = 4.dp),
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

private val Unavailable.summary: String
    get() = when (this) {
        Unavailable.TurnedOff -> "Off"
        Unavailable.NoAnalysis -> "No analysis"
        Unavailable.NoAccess -> "No access"
    }
