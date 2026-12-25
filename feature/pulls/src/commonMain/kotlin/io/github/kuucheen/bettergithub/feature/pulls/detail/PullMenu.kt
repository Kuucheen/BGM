package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.EditTitleDialog
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.feature.pulls.list.chosen
import io.github.kuucheen.bettergithub.feature.pulls.list.isOpen
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeStatus
import io.github.kuucheen.bettergithub.feature.pulls.merge.isFinished
import io.github.kuucheen.bettergithub.feature.pulls.shared.BranchPicker

private enum class PullDialog { Title, Base }

/** The bell and the menu in the bar at the top of a pull request. */
@Composable
internal fun PullBarActions(pull: PullDetail, models: PullModels) {
    val status by models.merge.status.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<PullDialog?>(null) }
    val metadata = pull.metadata
    if (metadata.permissions.canSubscribe) {
        IconButton(
            if (metadata.isSubscribed) Octicons.BellSlash24 else Octicons.Bell24,
            if (metadata.isSubscribed) "Unsubscribe" else "Subscribe",
            { models.pull.metadata.setSubscribed(metadata, !metadata.isSubscribed) },
        )
    }
    ActionMenu(pullMenu(pull, models, status.valueOrNull) { dialog = it }) { KebabButton(it) }
    when (dialog) {
        PullDialog.Title -> EditTitleDialog(pull.title, models.pull::setTitle) { dialog = null }
        PullDialog.Base -> ChangeBaseDialog(pull, models) { dialog = null }
        null -> Unit
    }
}

@Composable
private fun pullMenu(pull: PullDetail, models: PullModels, status: MergeStatus?, open: (PullDialog) -> Unit): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val url = pull.body.url
    val isOpen = !pull.state.isFinished
    return buildList {
        if (pull.canUpdate) add(MenuItem("Edit title", Octicons.Pencil16) { open(PullDialog.Title) })
        if (pull.canUpdate && isOpen) add(MenuItem("Change base branch", Octicons.GitBranch16) { open(PullDialog.Base) })
        if (status != null && pull.canUpdate && pull.state == SubjectState.PullOpen) {
            add(MenuItem("Convert to draft", Octicons.GitPullRequestDraft16) { models.merge.setDraft(status, true) })
        }
        if (pull.maintainersCanPush != null && pull.isAuthor && isOpen) {
            val allowed = pull.maintainersCanPush
            add(
                MenuItem("Allow edits by maintainers", Octicons.People16, selected = allowed) {
                    models.pull.setMaintainersCanPush(!allowed)
                },
            )
        }
        val command = "gh pr checkout ${pull.number}"
        add(MenuItem("Copy checkout command", Octicons.Terminal16, startsGroup = true) { copy(command, "Copied the command") })
        add(MenuItem("Copy link", Octicons.Copy16) { copy(url, "Copied the link") })
        add(MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) })
    }
}

/** Lets the user choose another base branch and explains the consequences first. */
@Composable
private fun ChangeBaseDialog(pull: PullDetail, models: PullModels, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val branch = chosen
    if (branch == null) {
        BranchPicker(pull.repo, pull.baseBranch, { chosen = it }, { if (chosen == null) onDismiss() }, title = "Choose a base branch")
    } else {
        ConfirmDialog(
            title = "Change the base to $branch?",
            text = "Some commits from the old base branch may be removed from the timeline, and old review comments may become outdated.",
            confirmText = "Change base",
            onConfirm = {
                models.pull.setBase(branch).invokeOnCompletion { models.merge.status.refresh() }
                onDismiss()
            },
            onDismiss = onDismiss,
        )
    }
}
