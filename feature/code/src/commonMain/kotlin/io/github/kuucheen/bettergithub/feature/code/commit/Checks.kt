package io.github.kuucheen.bettergithub.feature.code.commit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckConclusionState
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckStatusState
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitChecksQuery
import io.github.kuucheen.bettergithub.feature.code.history.toCheckState
import kotlin.time.Duration

@Immutable
data class CheckEntry(
    val name: String,
    val state: CheckState,
    val description: String?,
    val url: String?,
    val duration: Duration? = null,
)

private val failures = setOf(
    CheckConclusionState.FAILURE, CheckConclusionState.TIMED_OUT, CheckConclusionState.STARTUP_FAILURE,
)

private fun checkState(status: CheckStatusState, conclusion: CheckConclusionState?): CheckState = when {
    status == CheckStatusState.QUEUED || status == CheckStatusState.WAITING || status == CheckStatusState.REQUESTED -> CheckState.Queued
    status != CheckStatusState.COMPLETED -> CheckState.Pending
    conclusion in failures -> CheckState.Failure
    conclusion == CheckConclusionState.SUCCESS -> CheckState.Success
    conclusion == CheckConclusionState.SKIPPED -> CheckState.Skipped
    conclusion == CheckConclusionState.CANCELLED -> CheckState.Cancelled
    conclusion == CheckConclusionState.ACTION_REQUIRED -> CheckState.ActionRequired
    else -> CheckState.Neutral
}

private fun CommitChecksQuery.Node.toEntry(): CheckEntry? {
    onCheckRun?.let { run ->
        val workflow = run.checkSuite?.workflowRun
        val started = run.startedAt
        val ended = run.completedAt
        return CheckEntry(
            name = listOfNotNull(workflow?.workflow?.name, run.name).joinToString(" / ") + workflow?.event?.let { " ($it)" }.orEmpty(),
            state = checkState(run.status, run.conclusion),
            description = run.title ?: run.checkSuite?.app?.name,
            url = run.detailsUrl,
            duration = if (started != null && ended != null) ended - started else null,
        )
    }
    return onStatusContext?.let { CheckEntry(it.context, it.state.toCheckState() ?: CheckState.Neutral, it.description, it.targetUrl) }
}

/** All checks of a commit, with those first that need attention. */
suspend fun GitHubClient.loadChecks(repo: RepoId, commit: String): List<CheckEntry> {
    val entries = mutableListOf<CheckEntry>()
    var cursor: String? = null
    do {
        val contexts = query(CommitChecksQuery(repo.owner, repo.name, "$commit^{commit}", cursor))
            .repository?.`object`?.onCommit?.statusCheckRollup?.contexts ?: break
        contexts.nodes.orEmpty().mapNotNullTo(entries) { it?.toEntry() }
        cursor = contexts.pageInfo.endCursor.takeIf { contexts.pageInfo.hasNextPage }
    } while (cursor != null)
    val order = listOf(
        CheckState.Failure,
        CheckState.ActionRequired,
        CheckState.Cancelled,
        CheckState.Pending,
        CheckState.Queued,
        CheckState.Success,
    )
    return entries.sortedWith(compareBy(
        { entry -> order.indexOf(entry.state).let { if (it < 0) order.size else it } },
        { it.name.lowercase() },
    ))
}

@Composable
fun ChecksSheet(checks: Loader<List<CheckEntry>>, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    BottomSheet(onDismiss, "Checks", scrollable = false) {
        LoadContent(checks, Modifier.height(480.dp)) { entries ->
            LazyColumn(Modifier.fillMaxWidth()) {
                items(entries) { entry ->
                    CheckRow(entry, onClick = entry.url?.let { url ->
                        {
                            onDismiss()
                            navigator.openUrl(url)
                        }
                    })
                    Divider()
                }
            }
        }
    }
}

@Composable
private fun CheckRow(entry: CheckEntry, onClick: (() -> Unit)?) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        leading = { CheckIcon(entry.state) },
        trailing = entry.duration?.let { { Text(it.formatShort(), style = PrimerTheme.typography.caption, color = muted) } },
    ) {
        Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        entry.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
