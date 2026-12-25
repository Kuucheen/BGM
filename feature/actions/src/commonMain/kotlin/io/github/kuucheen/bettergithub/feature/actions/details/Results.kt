package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.actions.api.Annotation
import io.github.kuucheen.bettergithub.feature.actions.api.AnnotationLevel
import io.github.kuucheen.bettergithub.feature.actions.api.Artifact
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberCopy
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.add

@Composable
fun AnnotationRow(annotation: Annotation, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    val (icon, color) = when (annotation.level) {
        AnnotationLevel.Error -> Octicons.XCircle16 to colors.danger
        AnnotationLevel.Warning -> Octicons.Alert16 to colors.attention
        AnnotationLevel.Notice -> Octicons.Info16 to colors.accent
    }
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, annotation.level.name, Modifier.padding(top = 2.dp), color) },
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            annotation.title ?: annotation.jobName,
            style = PrimerTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(annotation.message, style = PrimerTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
        val place = listOfNotNull(
            annotation.jobName.takeIf { annotation.title != null },
            annotation.path?.let { if (annotation.firstLine > 0) "$it#L${annotation.firstLine}" else it },
        )
        if (place.isNotEmpty()) MutedCaption(place.joinToString(" · "))
    }
}

@Composable
fun ArtifactRow(artifact: Artifact, mayDelete: Boolean, model: RunModel) {
    val copy = rememberCopy()
    var asksDelete by remember { mutableStateOf(false) }
    val menu = buildList {
        artifact.digest?.let { digest -> add(MenuItem("Copy digest", Octicons.Copy16, description = digest) { copy(digest) }) }
        if (mayDelete && !artifact.expired) add(MenuItem("Delete artifact", Octicons.Trash16, danger = true) { asksDelete = true })
    }
    ActionListItem(
        onClick = if (artifact.expired) null else { { model.download(artifact) } },
        enabled = !artifact.expired,
        leading = { Octicon(Octicons.Package16, null, tint = PrimerTheme.colors.foreground.muted) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (artifact.expired) {
                    Label("Expired")
                } else {
                    IconButton(Octicons.Download16, "Download ${artifact.name}", { model.download(artifact) })
                }
                if (menu.isNotEmpty()) ActionMenu(menu) { KebabButton(it, contentDescription = "Options for ${artifact.name}") }
            }
        },
    ) {
        Text(artifact.name, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val expiry = artifact.expiresAt?.takeIf { !artifact.expired }?.let { "expires ${it.formatDate()}" }
        MutedCaption(listOfNotNull(formatBytes(artifact.sizeInBytes), expiry).joinToString(" · "))
    }
    if (asksDelete) {
        ConfirmDialog(
            "Delete ${artifact.name}?",
            "Nobody will be able to download this artifact any more.",
            "Delete artifact",
            onConfirm = { model.delete(artifact) },
            onDismiss = { asksDelete = false },
            danger = true,
        )
    }
}

/** How long the run took, and what of it GitHub charges for. */
@Composable
fun UsageSheet(model: RunModel, onDismiss: () -> Unit) {
    val usage by model.usage.state.collectAsStateWithLifecycle()
    val jobs by model.jobs.state.collectAsStateWithLifecycle()
    val times = jobs.valueOrNull.orEmpty().mapNotNull { job -> job.duration()?.let { job to it } }.sortedByDescending { it.second }
    BottomSheet(onDismiss, title = "Usage") {
        when (val state = usage) {
            LoadState.Loading -> SkeletonList(rows = 2, avatar = false)
            is LoadState.Failed -> Banner(state.error.message, Modifier.padding(16.dp), BannerVariant.Warning)
            is LoadState.Loaded -> {
                val billable = state.value.billable.filterValues { it.totalMs > 0 }
                state.value.runDurationMs?.let { UsageRow("Total duration", it.milliseconds) }
                billable.forEach { (system, time) -> UsageRow("Billable time on ${systemName(system)}", time.totalMs.milliseconds) }
                if (billable.isEmpty()) {
                    MutedCaption("This run has no billable time.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        }
        if (times.isNotEmpty()) {
            SectionHeader("Run time of jobs", count = times.size)
            UsageRow("All jobs together", times.fold(Duration.ZERO) { sum, (_, time) -> sum + time })
            times.forEach { (job, time) -> UsageRow(job.name, time) }
        }
    }
}

private fun systemName(key: String) = when (key) {
    "UBUNTU" -> "Ubuntu"
    "MACOS" -> "macOS"
    "WINDOWS" -> "Windows"
    else -> key.lowercase().replace('_', ' ')
}

@Composable
private fun UsageRow(label: String, time: Duration) {
    ActionListItem(trailing = { Text(time.formatShort(), style = PrimerTheme.typography.bodySmall) }) {
        Text(label, style = PrimerTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
