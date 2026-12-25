package io.github.kuucheen.bettergithub.feature.actions.runs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.actions.api.Workflow
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberCopy
import kotlinx.serialization.json.add

private const val ALL_WORKFLOWS = 0L

/** Which workflow the list is about, with everything that can be done with it. A null [workflow] stands for all of them. */
@Composable
fun WorkflowHeader(repo: RepoId, workflow: Workflow?, totalRuns: Int?, mayChange: Boolean, model: ActionsModel) {
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).clip(PrimerShape).clickable(
                    onClickLabel = "Choose a workflow",
                ) { choosing = true }.padding(vertical = 4.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        workflow?.title ?: "All workflows",
                        Modifier.weight(1f, fill = false),
                        style = PrimerTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Octicon(Octicons.TriangleDown16, null, tint = PrimerTheme.colors.foreground.muted)
                }
                val runs = totalRuns?.let { plural(it, "workflow run") } ?: "Loading runs"
                Text(
                    if (workflow?.hasFile == true) "${workflow.fileName} · $runs" else runs,
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            if (workflow != null) WorkflowMenu(repo, workflow, mayChange, model)
        }
        if (workflow != null) WorkflowNotice(workflow, mayChange, model)
    }
    if (choosing) WorkflowPanel(model, workflow?.id, onDismiss = { choosing = false })
}

@Composable
private fun WorkflowMenu(repo: RepoId, workflow: Workflow, mayChange: Boolean, model: ActionsModel) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val address = navigator.webUrl(Route.Actions(repo))?.takeIf { workflow.hasFile }?.let { "$it/workflows/${workflow.fileName}" }
    val items = buildList {
        if (workflow.hasFile) {
            add(MenuItem("View workflow file", Octicons.FileCode16) { navigator.navigate(Route.File(repo, path = workflow.path)) })
        }
        if (address != null) {
            add(
                MenuItem("Copy status badge", Octicons.Copy16, description = "As Markdown") { copy("[![${workflow.title}]($address/badge.svg)]($address)") },
            )
            add(MenuItem("Copy link", Octicons.Link16) { copy(address) })
        }
        if (mayChange && workflow.isActive) {
            add(MenuItem("Disable workflow", Octicons.Stop16, startsGroup = true) { model.setEnabled(workflow, false) })
        } else if (mayChange && !workflow.isDeleted) {
            add(MenuItem("Enable workflow", Octicons.Play16, startsGroup = true) { model.setEnabled(workflow, true) })
        }
    }
    if (items.isNotEmpty()) ActionMenu(items) { open -> KebabButton(open, contentDescription = "Workflow options") }
}

@Composable
private fun WorkflowNotice(workflow: Workflow, mayChange: Boolean, model: ActionsModel) {
    val text = when (workflow.state) {
        "disabled_manually" -> "This workflow was disabled manually."
        "disabled_inactivity" ->
            "This scheduled workflow is disabled because there hasn't been activity in this repository for at least 60 days."
        "disabled_fork" -> "This workflow is disabled because this repository is a fork and it runs on a schedule."
        "deleted" -> "The file of this workflow was deleted."
        else -> return
    }
    Banner(
        text,
        Modifier.padding(top = 8.dp, end = 8.dp),
        BannerVariant.Warning,
        action = if (mayChange && !workflow.isDeleted) {
            { Button("Enable workflow", { model.setEnabled(workflow, true) }) }
        } else {
            null
        },
    )
}

@Composable
private fun WorkflowPanel(model: ActionsModel, selected: Long?, onDismiss: () -> Unit) {
    val state by model.workflows.state.collectAsStateWithLifecycle()
    val workflows = state.valueOrNull.orEmpty().filterNot { it.isDeleted }.sortedBy { it.title.lowercase() }
    val byId = workflows.associateBy { it.id }
    SelectPanel(
        title = "Workflows",
        items = listOf(ALL_WORKFLOWS) + workflows.map { it.id },
        selected = setOf(selected ?: ALL_WORKFLOWS),
        onApply = { ids -> model.show(model.filter.value.copy(workflowId = ids.first().takeIf { it != ALL_WORKFLOWS })) },
        onDismiss = onDismiss,
        searchText = { id -> byId[id]?.let { "${it.title} ${it.fileName}" } ?: "All workflows" },
        multiSelect = false,
        loading = state is LoadState.Loading,
        placeholder = "Filter workflows",
    ) { id ->
        val workflow = byId[id]
        Column(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    workflow?.title ?: "All workflows",
                    Modifier.weight(1f, fill = false),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (workflow != null && !workflow.isActive) Label("Disabled", variant = LabelVariant.Attention)
            }
            if (workflow?.hasFile == true) {
                Text(workflow.fileName, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1)
            }
        }
    }
}
