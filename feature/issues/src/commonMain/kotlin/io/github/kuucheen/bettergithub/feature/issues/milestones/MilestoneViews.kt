package io.github.kuucheen.bettergithub.feature.issues.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.formatDay
import kotlin.math.roundToInt

/** `Due by March 5, 2026`, `Past due by …`, `Closed …` or `No due date`, and when it was last changed. */
@Composable
internal fun MilestoneDates(milestone: Milestone, modifier: Modifier = Modifier) {
    val due = milestone.dueOn?.let(::formatDay)
    FlowRow(modifier, Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
        when {
            milestone.isClosed -> IconText("Closed ${milestone.closedAt?.relativeTime().orEmpty()}".trim(), Octicons.Milestone16)
            due == null -> IconText("No due date", Octicons.Calendar16)
            milestone.isPastDue -> IconText("Past due by $due", Octicons.Alert16, color = PrimerTheme.colors.foreground.danger)
            else -> IconText("Due by $due", Octicons.Calendar16)
        }
        IconText("Last updated ${milestone.updatedAt.relativeTime()}", Octicons.Clock16)
    }
}

@Composable
internal fun MilestoneProgress(milestone: Milestone, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        val percent = (milestone.progress * 100).roundToInt()
        ProgressBar(milestone.progress)
        Text(
            "$percent% complete · ${formatNumber(milestone.openCount)} open · ${formatNumber(milestone.closedCount)} closed",
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

/** Lets the user confirm before deleting. The returned function opens the dialog. */
@Composable
internal fun rememberMilestoneDeletion(onDelete: (Milestone) -> Unit): (Milestone) -> Unit {
    var deleting by remember { mutableStateOf<Milestone?>(null) }
    deleting?.let { milestone ->
        ConfirmDialog(
            title = "Delete milestone",
            text = "Deleting \"${milestone.title}\" removes it from all of its issues and pull requests. This can't be undone.",
            confirmText = "Delete this milestone",
            danger = true,
            onConfirm = { onDelete(milestone) },
            onDismiss = { deleting = null },
        )
    }
    return { deleting = it }
}

internal fun milestoneMenu(
    milestone: Milestone,
    onEdit: () -> Unit,
    onSetClosed: (Boolean) -> Unit,
    onDelete: () -> Unit,
): List<MenuItem> = listOf(
    MenuItem("Edit", Octicons.Pencil16, onClick = onEdit),
    if (milestone.isClosed) {
        MenuItem("Reopen", Octicons.IssueReopened16) { onSetClosed(false) }
    } else {
        MenuItem("Close", Octicons.CheckCircle16) { onSetClosed(true) }
    },
    MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = true, onClick = onDelete),
)
