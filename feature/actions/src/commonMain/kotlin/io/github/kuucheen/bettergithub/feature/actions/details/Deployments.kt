package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.actions.api.DeploymentReview
import io.github.kuucheen.bettergithub.feature.actions.api.PendingDeployment
import kotlinx.coroutines.flow.mapNotNull

/** Environments that wait for approval or for a timer before jobs may deploy to them. */
@Composable
fun PendingDeployments(model: RunModel) {
    val state by model.pending.state.collectAsStateWithLifecycle()
    val pending = state.valueOrNull.orEmpty()
    var reviewing by rememberSaveable { mutableStateOf(false) }
    // Kept here, so that it is still there if GitHub can't be reached.
    var comment by rememberSaveable { mutableStateOf("") }
    if (pending.isEmpty()) return
    BorderBox(
        Modifier.padding(horizontal = 16.dp).padding(top = 16.dp),
        header = {
            Octicon(Octicons.Clock16, null, tint = PrimerTheme.colors.foreground.attention)
            Text("Waiting for review", Modifier.padding(start = 8.dp).weight(1f), style = PrimerTheme.typography.titleSmall)
            if (pending.any { it.currentUserCanApprove }) {
                Button("Review", { reviewing = true }, variant = ButtonVariant.Primary, size = ButtonSize.Small)
            }
        },
        borderColor = PrimerTheme.colors.border.attentionEmphasis,
    ) {
        pending.forEach { deployment ->
            ActionListItem(deployment.environment.name, description = deployment.waitsFor(), icon = Octicons.Rocket16)
        }
    }
    if (reviewing) ReviewSheet(pending.filter { it.currentUserCanApprove }, comment, { comment = it }, model, onDismiss = { reviewing = false })
}

private fun PendingDeployment.waitsFor(): String? {
    val names = reviewers.mapNotNull { it.reviewer.login ?: it.reviewer.name }
    return when {
        names.isNotEmpty() -> "Needs approval from " + names.joinToString(" or ")
        waitTimer > 0 -> "Waits for ${plural(waitTimer, "minute")}"
        else -> null
    }
}

@Composable
private fun ReviewSheet(
    pending: List<PendingDeployment>,
    comment: String,
    onComment: (String) -> Unit,
    model: RunModel,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(pending.map { it.environment.id }.toSet()) }
    fun finish(approve: Boolean) {
        model.review(chosen.toList(), approve, comment.trim(), onDone = { onComment("") })
        onDismiss()
    }
    BottomSheet(onDismiss, title = "Review pending deployments") {
        Column(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp)) {
            pending.forEach { deployment ->
                val id = deployment.environment.id
                CheckboxRow(deployment.environment.name, id in chosen, { chosen = if (it) chosen + id else chosen - id })
            }
        }
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Leave a comment") { TextInput(comment, onComment, minLines = 3) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Reject", { finish(false) }, Modifier.weight(1f), ButtonVariant.Danger, enabled = chosen.isNotEmpty())
                Button("Approve and deploy", { finish(true) }, Modifier.weight(1f), ButtonVariant.Primary, enabled = chosen.isNotEmpty())
            }
        }
    }
}

@Composable
fun ReviewRow(review: DeploymentReview) {
    val approved = review.state == "approved"
    val colors = PrimerTheme.colors.foreground
    ActionListItem(
        leading = {
            Octicon(if (approved) Octicons.Check16 else Octicons.X16, null, tint = if (approved) colors.success else colors.danger)
        },
    ) {
        val environments = review.environments.joinToString { it.name }
        Text("${review.user?.login ?: "Somebody"} ${review.state} $environments", style = PrimerTheme.typography.bodyMedium)
        if (review.comment.isNotBlank()) Text(review.comment, style = PrimerTheme.typography.bodySmall, color = colors.muted)
    }
}
