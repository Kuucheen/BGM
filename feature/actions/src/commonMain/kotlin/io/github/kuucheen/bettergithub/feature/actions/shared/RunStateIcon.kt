package io.github.kuucheen.bettergithub.feature.actions.shared

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.actions.api.RunState

/** The icon github.com shows for the state of a run, job or step. It turns while something is in progress. */
@Composable
fun RunStateIcon(state: RunState, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    if (state == RunState.InProgress) {
        InProgressIcon(modifier, size)
    } else {
        Octicon(state.icon, state.title, modifier, state.color(), size)
    }
}

private val RunState.icon: ImageVector
    get() = when (this) {
        RunState.Success -> Octicons.CheckCircleFill16
        RunState.Failure, RunState.StartupFailure, RunState.TimedOut -> Octicons.XCircleFill16
        RunState.Cancelled -> Octicons.Stop16
        RunState.Skipped -> Octicons.Skip16
        RunState.Neutral -> Octicons.SquareFill16
        RunState.Stale -> Octicons.IssueReopened16
        RunState.ActionRequired -> Octicons.Alert16
        RunState.InProgress -> Octicons.DotFill16
        RunState.Queued -> Octicons.Circle16
        RunState.Waiting, RunState.Pending -> Octicons.Clock16
    }

@Composable
fun RunState.color(): Color {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        RunState.Success -> colors.success
        RunState.Failure, RunState.StartupFailure, RunState.TimedOut -> colors.danger
        RunState.ActionRequired, RunState.InProgress, RunState.Queued, RunState.Waiting, RunState.Pending -> colors.attention
        RunState.Cancelled, RunState.Skipped, RunState.Neutral, RunState.Stale -> colors.muted
    }
}

/** A dot inside of a ring with a bright part that goes around. */
@Composable
private fun InProgressIcon(modifier: Modifier, size: Dp) {
    val color = PrimerTheme.colors.foreground.attention
    val track = PrimerTheme.colors.border.default
    val angle by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)))
    Canvas(modifier.size(size).semantics { contentDescription = RunState.InProgress.title }) {
        val stroke = this.size.minDimension / 8
        val inset = Offset(stroke / 2, stroke / 2)
        val ring = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(track, 0f, 360f, useCenter = false, topLeft = inset, size = ring, style = Stroke(stroke))
        drawArc(color, angle, 130f, useCenter = false, topLeft = inset, size = ring, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = this.size.minDimension / 4)
    }
}
