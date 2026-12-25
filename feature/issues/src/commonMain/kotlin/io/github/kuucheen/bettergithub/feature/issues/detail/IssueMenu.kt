package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.EditTitleDialog
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class IssueDialog { Title, Relations, Duplicate, Transfer, Delete }

/** The bell and the menu in the bar at the top of an issue. */
@Composable
internal fun IssueBarActions(issue: IssueDetails, model: IssueModel) {
    var dialog by rememberSaveable { mutableStateOf<IssueDialog?>(null) }
    val metadata = issue.metadata
    if (metadata.permissions.canSubscribe) {
        IconButton(
            if (metadata.isSubscribed) Octicons.BellSlash24 else Octicons.Bell24,
            if (metadata.isSubscribed) "Unsubscribe" else "Subscribe",
            { model.metadata.setSubscribed(metadata, !metadata.isSubscribed) },
        )
    }
    ActionMenu(issueMenu(issue, model) { dialog = it }) { KebabButton(it) }
    dialog?.let { IssueDialogs(it, issue, model) { dialog = null } }
}

@Composable
private fun issueMenu(issue: IssueDetails, model: IssueModel, open: (IssueDialog) -> Unit): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val permissions = issue.permissions
    val url = issue.subject.url
    return buildList {
        if (permissions.canEdit) add(MenuItem("Edit title", Octicons.Pencil16) { open(IssueDialog.Title) })
        if (permissions.canRelate) add(MenuItem("Sub-issues and relationships", Octicons.IssueTracks16) { open(IssueDialog.Relations) })
        if (permissions.canClose) {
            addAll(closeMenu(model::closeNow, onDuplicate = { open(IssueDialog.Duplicate) }).map(::withoutDescription))
        }
        if (permissions.canReopen) add(MenuItem("Reopen issue", Octicons.IssueReopened16, onClick = model::reopenNow))
        if (permissions.canMaintain) {
            val pinText = if (issue.isPinned) "Unpin issue" else "Pin issue"
            val pinIcon = if (issue.isPinned) Octicons.PinSlash16 else Octicons.Pin16
            add(MenuItem(pinText, pinIcon, startsGroup = true) { model.setPinned(!issue.isPinned) })
            add(MenuItem("Transfer issue", Octicons.ArrowRight16) { open(IssueDialog.Transfer) })
        }
        if (permissions.canConvert) {
            add(MenuItem("Convert to discussion", Octicons.CommentDiscussion16, "Opens github.com") { navigator.openInBrowser(url) })
        }
        if (permissions.canDelete) add(MenuItem("Delete issue", Octicons.Trash16, danger = true) { open(IssueDialog.Delete) })
        add(MenuItem("Copy link", Octicons.Copy16, startsGroup = true) { copy(url, "Link copied") })
        add(MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) })
    }
}

/** Next to so many other entries the explanations would only take up space. */
private fun withoutDescription(item: MenuItem) = MenuItem(item.text, item.icon, onClick = item.onClick)

@Composable
private fun IssueDialogs(dialog: IssueDialog, issue: IssueDetails, model: IssueModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    when (dialog) {
        IssueDialog.Title -> EditTitleDialog(issue.subject.title, model::editTitle, onDismiss)
        IssueDialog.Relations -> RelationsSheet(issue, model, onDismiss)
        IssueDialog.Duplicate -> IssuePicker("Duplicate of", issue.subject, onDismiss) {
            model.closeNow(IssueClosedStateReason.DUPLICATE, it.subject)
        }
        IssueDialog.Transfer -> TransferDialog(issue, model, onDismiss)
        IssueDialog.Delete -> ConfirmDialog(
            title = "Delete issue",
            text = "This can't be undone. Only administrators can delete issues, and the issue will disappear for everyone.",
            confirmText = "Delete this issue",
            danger = true,
            onConfirm = { model.delete(onDone = navigator::back) },
            onDismiss = onDismiss,
        )
    }
}

/** Chooses the new repository first, then asks for confirmation. */
@Composable
private fun TransferDialog(issue: IssueDetails, model: IssueModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<TransferTarget?>(null) }
    var createLabels by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val destination = target ?: return TransferPicker(issue.subject, { if (target == null) onDismiss() }) { target = it }
    val transfer: () -> Unit = {
        moving = true
        scope.launch {
            try {
                val moved = model.transfer(destination.id, createLabels)
                onDismiss()
                navigator.replace(moved.route)
            } catch (e: GitHubException) {
                error = e.message
            } finally {
                moving = false
            }
        }
    }
    PrimerDialog(
        title = "Transfer issue",
        onDismiss = { if (!moving) onDismiss() },
        buttons = {
            Button("Cancel", onDismiss, enabled = !moving)
            Button("Transfer issue", transfer, variant = ButtonVariant.Danger, loading = moving)
        },
    ) {
        Text("Move this issue to ${destination.repo}? Its assignees, labels and milestone are only kept if they exist there too.")
        CheckboxRow("Create missing labels", createLabels, { createLabels = it })
        error?.let { Banner(it, variant = BannerVariant.Critical) }
    }
}
