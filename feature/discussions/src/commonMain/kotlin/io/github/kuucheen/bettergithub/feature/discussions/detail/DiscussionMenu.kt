package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.EditTitleDialog
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.conversation.LockSheet
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.list.CategoryPanel

private enum class DiscussionDialog { Title, Category, Labels, Lock, Delete }

/** The bell and the menu in the bar at the top of a discussion. */
@Composable
internal fun DiscussionBarActions(discussion: DiscussionDetails, model: DiscussionModel) {
    var dialog by rememberSaveable { mutableStateOf<DiscussionDialog?>(null) }
    val metadata = discussion.metadata
    if (metadata.permissions.canSubscribe) {
        IconButton(
            if (metadata.isSubscribed) Octicons.BellSlash24 else Octicons.Bell24,
            if (metadata.isSubscribed) "Unsubscribe" else "Subscribe",
            { model.metadata.setSubscribed(metadata, !metadata.isSubscribed) },
        )
    }
    ActionMenu(discussionMenu(discussion, model) { dialog = it }) { KebabButton(it) }
    dialog?.let { DiscussionDialogs(it, discussion, model) { dialog = null } }
}

@Composable
private fun discussionMenu(discussion: DiscussionDetails, model: DiscussionModel, open: (DiscussionDialog) -> Unit): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val permissions = discussion.permissions
    val metadata = discussion.metadata
    val url = discussion.url
    return buildList {
        if (permissions.canEdit) {
            add(MenuItem("Edit title", Octicons.Pencil16) { open(DiscussionDialog.Title) })
            add(MenuItem("Change category", Octicons.CommentDiscussion16) { open(DiscussionDialog.Category) })
        }
        if (metadata.permissions.canLabel) add(MenuItem("Edit labels", Octicons.Tag16) { open(DiscussionDialog.Labels) })
        if (permissions.canClose) addAll(closeMenu(model::closeNow).map { MenuItem(it.text, it.icon, onClick = it.onClick) })
        if (permissions.canReopen) add(MenuItem("Reopen discussion", Octicons.CommentDiscussion16, onClick = model::reopenNow))
        if (metadata.permissions.canLock) {
            add(
                if (metadata.isLocked) {
                    MenuItem("Unlock conversation", Octicons.Unlock16) { model.metadata.unlock(metadata) }
                } else {
                    MenuItem("Lock conversation", Octicons.Lock16) { open(DiscussionDialog.Lock) }
                },
            )
        }
        if (permissions.canMaintain) {
            add(MenuItem("Pin or transfer", Octicons.Pin16, "Opens github.com") { navigator.openInBrowser(url) })
        }
        if (permissions.canDelete) add(MenuItem("Delete discussion", Octicons.Trash16, danger = true) { open(DiscussionDialog.Delete) })
        add(
            MenuItem("Create issue from discussion", Octicons.IssueOpened16, startsGroup = isNotEmpty()) {
                navigator.navigate(Route.NewIssue(discussion.repo, title = discussion.title, body = discussion.asIssueText()))
            },
        )
        add(MenuItem("Copy link", Octicons.Copy16) { copy(url, "Link copied") })
        add(MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) })
    }
}

/** The text github.com puts into an issue that is created from a discussion. */
internal fun DiscussionDetails.asIssueText(): String =
    "### Discussed in $url\n\n<div type='discussions-op-text'>\n\n" +
        "<sup>Originally posted by **${body.author.login}**</sup>\n${body.body}</div>"

@Composable
private fun DiscussionDialogs(dialog: DiscussionDialog, discussion: DiscussionDetails, model: DiscussionModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val metadata = discussion.metadata
    when (dialog) {
        DiscussionDialog.Title -> EditTitleDialog(discussion.title, model::editTitle, onDismiss)
        DiscussionDialog.Category -> ChangeCategoryPanel(discussion, model, onDismiss)
        DiscussionDialog.Labels -> LabelPicker(discussion.repo, metadata.labels, { model.metadata.setLabels(metadata, it) }, onDismiss)
        DiscussionDialog.Lock -> LockSheet({ model.metadata.lock(metadata, it) }, onDismiss)
        DiscussionDialog.Delete -> ConfirmDialog(
            title = "Delete discussion",
            text = "This can't be undone. The discussion and all of its comments will disappear for everyone.",
            confirmText = "Delete this discussion",
            danger = true,
            onConfirm = { model.delete(onDone = navigator::back) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ChangeCategoryPanel(discussion: DiscussionDetails, model: DiscussionModel, onDismiss: () -> Unit) {
    var categories by remember { mutableStateOf<List<CategoryUi>?>(null) }
    LaunchedEffect(Unit) {
        try {
            categories = model.categories()
        } catch (e: GitHubException) {
            model.showMessage(e.message)
            onDismiss()
        }
    }
    CategoryPanel(
        "Change category",
        categories ?: listOf(discussion.category),
        discussion.category,
        onDismiss,
        loading = categories == null,
    ) { if (it != null) model.setCategory(it) }
}
