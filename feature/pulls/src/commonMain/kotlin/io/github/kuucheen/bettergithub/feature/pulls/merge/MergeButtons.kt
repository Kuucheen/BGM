package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod

private enum class MergeDialog { Merge, Bypass, AutoMerge, Queue, JumpQueue }

/** The buttons at the bottom of the merge box, or why there are none. */
@Composable
internal fun MergeButtons(number: Int, status: MergeStatus, box: MergeBox, model: MergeModel) {
    var dialog by rememberSaveable { mutableStateOf<MergeDialog?>(null) }
    // Confirms what the user saw when opening the dialog, not commits that were pushed while it was open.
    val opened = remember(dialog) { status }
    Divider()
    Column(
        Modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted).padding(12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        val action = box.action
        if (action != null) MainButton(action, status, model, open = { dialog = it })
        if (action == MergeAction.MergeWhenReady && status.permissions.canJumpQueue) {
            Button("Jump to the front of the queue", { dialog = MergeDialog.JumpQueue }, Modifier.fillMaxWidth())
        }
        if (box.canBypass) {
            Button(
                "Merge without waiting for requirements",
                { dialog = MergeDialog.Bypass },
                Modifier.fillMaxWidth(),
                variant = ButtonVariant.Danger,
            )
        }
        val note = when {
            !status.permissions.canMerge -> "Only those with write access to this repository can merge pull requests."
            status.isStacked -> "Merging also merges the pull requests below it in the stack."
            else -> null
        }
        if (note != null) Text(note, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
    val close = { dialog = null }
    when (dialog) {
        MergeDialog.Merge -> MergeSheet(opened, "Merge pull request", close, model.failedMerge) {
            model.merge(opened, it, bypassRules = false)
        }
        MergeDialog.Bypass -> MergeSheet(
            opened,
            "Bypass rules and merge",
            close,
            model.failedMerge,
            isDangerous = true,
            confirmText = "Confirm bypass rules and merge",
        ) { model.merge(opened, it, bypassRules = true) }
        MergeDialog.AutoMerge -> MergeSheet(
            opened,
            "Enable auto-merge",
            close,
            model.failedMerge,
            confirmText = "Confirm auto-merge",
        ) { model.enableAutoMerge(opened, it) }
        MergeDialog.Queue -> ConfirmDialog(
            title = "Merge when ready",
            text = "#$number will be added to the merge queue of ${status.baseBranch} as soon as all requirements are met.",
            confirmText = "Confirm merge when ready",
            onConfirm = { model.mergeWhenReady(opened) },
            onDismiss = close,
        )
        MergeDialog.JumpQueue -> ConfirmDialog(
            title = "Jump to the front of the queue",
            text = "#$number will be merged next. All other pull requests in the queue have to be checked again.",
            confirmText = "Jump the queue",
            onConfirm = { model.mergeWhenReady(opened, jump = true) },
            onDismiss = close,
            danger = true,
        )
        null -> Unit
    }
}

@Composable
private fun MainButton(action: MergeAction, status: MergeStatus, model: MergeModel, open: (MergeDialog) -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    val method = status.methods.firstOrNull() ?: PullRequestMergeMethod.MERGE
    val look = when (action) {
        MergeAction.Merge -> ButtonLook(method.buttonText, ButtonVariant.Primary) { open(MergeDialog.Merge) }
        MergeAction.Blocked -> ButtonLook(method.buttonText, enabled = false) {}
        MergeAction.EnableAutoMerge -> ButtonLook("Enable auto-merge") { open(MergeDialog.AutoMerge) }
        MergeAction.DisableAutoMerge -> ButtonLook("Disable auto-merge") { model.disableAutoMerge(status) }
        MergeAction.MergeWhenReady -> ButtonLook("Merge when ready", ButtonVariant.Primary) { open(MergeDialog.Queue) }
        MergeAction.LeaveQueue -> ButtonLook("Remove from queue", ButtonVariant.Danger) { model.leaveQueue(status) }
        MergeAction.ReadyForReview -> ButtonLook("Ready for review") { model.setDraft(status, false) }
    }
    val key = if (action == MergeAction.ReadyForReview) "draft" else "merge"
    Button(look.text, look.onClick, Modifier.fillMaxWidth(), look.variant, enabled = look.enabled, loading = key in running)
}

private class ButtonLook(
    val text: String,
    val variant: ButtonVariant = ButtonVariant.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)
