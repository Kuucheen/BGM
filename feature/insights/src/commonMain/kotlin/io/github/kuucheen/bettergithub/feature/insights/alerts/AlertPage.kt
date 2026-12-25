package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.advisories.SeverityLabel
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader

/** One alert: what was found and where, how bad it is, and what can be done about it. */
@Composable
internal fun AlertPage(repo: RepoId, kind: AlertKind, number: Int, model: AlertsModel = rememberAlertsModel(repo, kind)) {
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    ShowMessages(model)
    LoadContent(model.alert(number)) { alert ->
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                Arrangement.spacedBy(20.dp),
            ) {
                AlertHeader(alert, kind)
                when (alert) {
                    is DependabotAlert -> DependabotDetails(repo, alert)
                    is CodeScanningAlert -> CodeScanningDetails(repo, alert)
                    is SecretScanningAlert -> SecretScanningDetails(repo, alert, model)
                }
            }
            if (canWrite && (alert.isOpen || alert.isDismissed)) AlertActions(alert, kind, model)
        }
    }
}

@Composable
private fun AlertHeader(alert: Alert, kind: AlertKind) {
    val background = PrimerTheme.colors.background
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(alert.title, style = PrimerTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            StateLabel(alert.stateTitle, alert.icon(kind), if (alert.isOpen) background.openEmphasis else background.doneEmphasis)
            alert.severity?.let { SeverityLabel(it) }
            Text(
                "Opened ${alert.createdAt.relativeTime()}",
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
        alert.closing?.let { Banner(it.describe(kind), title = it.comment?.ifBlank { null }?.let { comment -> "“$comment”" }) }
    }
}

private fun Closing.describe(kind: AlertKind): String = buildString {
    append(by?.login ?: "Somebody")
    append(" closed this")
    kind.reasonTitle(reason)?.let { append(" as “$it”") }
    at?.let { append(" ${it.relativeTime()}") }
    append('.')
}

@Composable
private fun AlertActions(alert: Alert, kind: AlertKind, model: AlertsModel) {
    val running by model.running.collectAsStateWithLifecycle()
    var asksForReason by rememberSaveable { mutableStateOf(false) }
    var asksToReopen by rememberSaveable { mutableStateOf(false) }
    Divider()
    Button(
        if (alert.isOpen) kind.closeTitle else "Reopen alert",
        { if (alert.isOpen) asksForReason = true else asksToReopen = true },
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        variant = ButtonVariant.Default,
        size = ButtonSize.Large,
        loading = "alert" in running,
    )
    if (asksForReason) CloseAlertSheet(kind, { reason, comment -> model.close(alert.number, reason, comment) }, { asksForReason = false })
    if (asksToReopen) {
        ConfirmDialog(
            title = "Reopen this alert?",
            text = "It will be listed with the open alerts again.",
            confirmText = "Reopen",
            onConfirm = { model.reopen(alert.number) },
            onDismiss = { asksToReopen = false },
        )
    }
}
