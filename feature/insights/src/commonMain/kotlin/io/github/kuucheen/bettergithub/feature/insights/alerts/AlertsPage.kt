package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.insights.advisories.SeverityLabel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun rememberAlertsModel(
    repo: RepoId,
    kind: AlertKind,
): AlertsModel = koinViewModel(key = "alerts:$repo:$kind") { parametersOf(repo, kind) }

@Composable
internal fun AlertsPage(repo: RepoId, kind: AlertKind, onOpen: (Int) -> Unit, model: AlertsModel = rememberAlertsModel(repo, kind)) {
    val filter by model.filter.collectAsStateWithLifecycle()
    val state by model.alerts.state.collectAsStateWithLifecycle()
    val canAdminister = rememberRepoHeader(repo)?.canAdminister == true
    val unavailable = state.error?.takeIf { state.items.isEmpty() }?.unavailable()
    ShowMessages(model)
    // The user may come back from the settings, where the alerts can be turned on.
    LaunchedEffect(Unit) { if (unavailable != null) model.alerts.refresh() }
    if (unavailable != null) return UnavailableAlerts(repo, kind, unavailable, canAdminister)
    Column {
        SegmentedControl(
            listOf("Open", "Closed"), if (filter.isOpen) 0 else 1, { model.setFilter(filter.copy(isOpen = it == 0)) },
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        AlertFilters(kind, filter, model::setFilter)
        Divider()
        PagedList(
            model.alerts, Alert::number, empty = { NoAlerts(kind, filter) { model.setFilter(AlertFilter(isOpen = filter.isOpen)) } },
        ) { alert ->
            AlertRow(alert, kind) { onOpen(alert.number) }
        }
    }
}

private val ECOSYSTEMS = listOf(
    "actions" to "GitHub Actions", "composer" to "Composer", "erlang" to "Erlang", "go" to "Go", "maven" to "Maven", "npm" to "npm",
    "nuget" to "NuGet", "pip" to "pip", "pub" to "Pub", "rubygems" to "RubyGems", "rust" to "Rust", "swift" to "Swift",
)

@Composable
private fun AlertFilters(kind: AlertKind, filter: AlertFilter, onChange: (AlertFilter) -> Unit) {
    FilterBar {
        if (kind != AlertKind.SecretScanning) {
            FilterMenu("Severity", Severity.entries.map { it to it.title }, filter.severity) { onChange(filter.copy(severity = it)) }
        }
        when (kind) {
            AlertKind.Dependabot -> {
                FilterMenu("Ecosystem", ECOSYSTEMS, filter.ecosystem) { onChange(filter.copy(ecosystem = it)) }
                FilterMenu(
                    "Scope", listOf("runtime" to "Runtime", "development" to "Development"), filter.scope,
                ) { onChange(filter.copy(scope = it)) }
            }
            AlertKind.SecretScanning -> {
                val validities = listOf("active" to "Active", "inactive" to "Inactive", "unknown" to "Unknown")
                FilterMenu("Validity", validities, filter.validity) { onChange(filter.copy(validity = it)) }
            }
            AlertKind.CodeScanning -> Unit
        }
        ActionMenu(
            AlertSort.entries.map { MenuItem(it.title, selected = it == filter.sort) { onChange(filter.copy(sort = it)) } },
        ) { open ->
            FilterChip(if (filter.sort == AlertSort.Newest) "Sort" else filter.sort.title, filter.sort != AlertSort.Newest, open)
        }
    }
}

/** A chip that shows the chosen value instead of its [title]. The first entry of its menu removes the choice. */
@Composable
private fun <T : Any> FilterMenu(title: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T?) -> Unit) {
    val items = listOf(MenuItem("Any", selected = selected == null) { onSelect(null) }) +
        options.map { (value, name) -> MenuItem(name, selected = value == selected) { onSelect(value) } }
    ActionMenu(items) { open -> FilterChip(options.firstOrNull { it.first == selected }?.second ?: title, selected != null, open) }
}

@Composable
private fun NoAlerts(kind: AlertKind, filter: AlertFilter, onReset: () -> Unit) {
    if (filter == AlertFilter(isOpen = filter.isOpen, sort = filter.sort)) {
        Blankslate(if (filter.isOpen) "No open alerts" else "No closed alerts", description = kind.purpose, icon = Octicons.ShieldCheck24)
    } else {
        Blankslate("No alerts match", icon = Octicons.Search24) { Button("Clear filters", onReset) }
    }
}

@Composable
private fun AlertRow(alert: Alert, kind: AlertKind, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(alert.icon(kind), alert.stateTitle, tint = if (alert.isOpen) colors.open else colors.done) },
        verticalAlignment = Alignment.Top,
    ) {
        Text(alert.title, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (alert.origin.isNotEmpty()) {
            Text(
                alert.origin,
                style = PrimerTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            alert.severity?.let { SeverityLabel(it) }
            val time = if (alert.isOpen) "opened ${alert.createdAt.relativeTime()}" else alert.stateTitle.lowercase()
            Text("#${alert.number} $time", style = PrimerTheme.typography.caption, color = colors.muted)
        }
    }
}

internal fun Alert.icon(kind: AlertKind) = when {
    isOpen -> kind.icon
    isDismissed -> Octicons.ShieldSlash16
    else -> Octicons.ShieldCheck16
}
