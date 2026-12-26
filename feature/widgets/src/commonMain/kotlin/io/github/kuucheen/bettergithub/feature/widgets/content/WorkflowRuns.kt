package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
private data class Run(
    val id: Long,
    val name: String? = null,
    val displayTitle: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    val headBranch: String? = null,
    val createdAt: Instant,
)

internal suspend fun GitHubClient.workflowRuns(repository: String): WidgetContent {
    val runs = getPage<Run>("/repos/$repository/actions/runs", null, itemsKey = "workflow_runs", perPage = MAX_ROWS).items
    return WidgetContent(
        loadedAt = 0,
        rows = runs.map { run ->
            val state = runState(run.status, run.conclusion)
            WidgetRow(
                icon = state.icon,
                tone = state.tone,
                title = run.displayTitle.ifBlank { run.name.orEmpty() },
                detail = listOfNotNull(run.name?.ifBlank { null }, run.headBranch).joinToString(" · "),
                url = "${host.webUrl}/$repository/actions/runs/${run.id}",
                time = run.createdAt.epochSeconds,
                status = state.text,
                statusTone = state.tone,
            )
        },
    )
}

internal data class RunState(val text: String, val icon: WidgetIcon, val tone: WidgetTone)

/** GitHub only gives completed runs a [conclusion]. */
internal fun runState(status: String?, conclusion: String?): RunState = when (conclusion ?: status) {
    "success" -> RunState("Success", WidgetIcon.CheckCircle, WidgetTone.Success)
    "failure" -> RunState("Failure", WidgetIcon.XCircle, WidgetTone.Danger)
    "startup_failure" -> RunState("Startup failure", WidgetIcon.XCircle, WidgetTone.Danger)
    "timed_out" -> RunState("Timed out", WidgetIcon.XCircle, WidgetTone.Danger)
    "cancelled" -> RunState("Cancelled", WidgetIcon.Skip, WidgetTone.Muted)
    "skipped" -> RunState("Skipped", WidgetIcon.Skip, WidgetTone.Muted)
    "action_required" -> RunState("Action required", WidgetIcon.Alert, WidgetTone.Attention)
    "in_progress" -> RunState("In progress", WidgetIcon.Sync, WidgetTone.Attention)
    "waiting" -> RunState("Waiting", WidgetIcon.Dot, WidgetTone.Attention)
    "queued", "requested", "pending" -> RunState("Queued", WidgetIcon.Dot, WidgetTone.Attention)
    else -> RunState("Completed", WidgetIcon.CheckCircle, WidgetTone.Muted)
}
