package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReportedContentClassifiers
import io.github.kuucheen.bettergithub.core.ui.Copy
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.ktor.http.encodeURLParameter

private enum class CommentDialog { Hide, Delete }

private val DELETABLE_KINDS =
    setOf(CommentKind.IssueComment, CommentKind.Review, CommentKind.ReviewComment, CommentKind.DiscussionComment)

/** The three dots of a comment. [extraItems] come first. */
@Composable
internal fun CommentMenu(comment: CommentUi, conversation: Conversation, extraItems: List<MenuItem>, onEdit: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val controller = conversation.comments
    var dialog by remember { mutableStateOf<CommentDialog?>(null) }
    val items = buildList {
        addAll(extraItems)
        addAll(sharingItems(comment, conversation, navigator, copy))
        if (controller != null) addAll(changingItems(comment, controller, onEdit) { dialog = it })
        add(MenuItem("Open in browser", Octicons.LinkExternal16, startsGroup = true) { navigator.openInBrowser(comment.url) })
        if (!comment.viewerDidAuthor) {
            add(
                MenuItem("Report content", Octicons.Report16, description = "Opens github.com") {
                    navigator.openInBrowser(comment.reportUrl())
                },
            )
        }
    }
    ActionMenu(items) { open -> KebabButton(open, contentDescription = "Comment actions") }
    if (controller != null) {
        when (dialog) {
            CommentDialog.Hide -> HideSheet(onHide = { controller.hide(comment, it) }, onDismiss = { dialog = null })
            CommentDialog.Delete -> ConfirmDialog(
                title = "Delete comment",
                text = "Are you sure you want to delete this comment? This can't be undone.",
                confirmText = "Delete",
                onConfirm = { controller.delete(comment) },
                onDismiss = { dialog = null },
                danger = true,
            )
            null -> Unit
        }
    }
}

private fun sharingItems(
    comment: CommentUi,
    conversation: Conversation,
    navigator: Navigator,
    copy: Copy,
): List<MenuItem> = buildList {
    add(MenuItem("Copy link", Octicons.Link16, startsGroup = isNotEmpty()) { copy(comment.url, "Link copied") })
    add(MenuItem("Copy Markdown", Octicons.Copy16, enabled = comment.body.isNotBlank()) { copy(comment.body, "Markdown copied") })
    conversation.onQuote?.let { quote ->
        add(MenuItem("Quote reply", Octicons.Quote16, enabled = comment.body.isNotBlank()) { quote(comment) })
    }
    add(
        MenuItem("Reference in new issue", Octicons.IssueOpened16) {
            navigator.navigate(Route.NewIssue(conversation.repo, title = comment.firstLine(), body = comment.asReference()))
        },
    )
}

private fun changingItems(
    comment: CommentUi,
    controller: CommentController,
    onEdit: () -> Unit,
    show: (CommentDialog) -> Unit,
): List<MenuItem> = buildList {
    if (comment.viewerCanUpdate && comment.kind != CommentKind.CommitComment) {
        add(MenuItem("Edit", Octicons.Pencil16, startsGroup = true, onClick = onEdit))
    }
    if (comment.viewerCanPin) add(MenuItem("Pin", Octicons.Pin16, startsGroup = isEmpty()) { controller.setPinned(comment, true) })
    if (comment.viewerCanUnpin) {
        add(MenuItem("Unpin", Octicons.PinSlash16, startsGroup = isEmpty()) { controller.setPinned(comment, false) })
    }
    if (comment.viewerCanMinimize && !comment.isMinimized) {
        add(MenuItem("Hide", Octicons.EyeClosed16, startsGroup = isEmpty()) { show(CommentDialog.Hide) })
    }
    if (comment.viewerCanUnminimize && comment.isMinimized) {
        add(MenuItem("Unhide", Octicons.Eye16, startsGroup = isEmpty()) { controller.unhide(comment) })
    }
    if (comment.viewerCanDelete && comment.kind in DELETABLE_KINDS) {
        add(MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = isEmpty()) { show(CommentDialog.Delete) })
    }
}

@Composable
private fun HideSheet(onHide: (ReportedContentClassifiers) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title = "Choose a reason for hiding this comment") {
        HIDE_REASONS.forEach { (reason, title) ->
            ActionListItem(title, onClick = {
                onHide(reason)
                onDismiss()
            })
        }
    }
}

internal fun CommentUi.firstLine(): String =
    body.lineSequence().map { it.trim().trimStart('#', '>', ' ') }.firstOrNull { it.isNotEmpty() }.orEmpty().take(100)

/** The text github.com puts into the new issue. */
internal fun CommentUi.asReference(): String = "$body\n\n_Originally posted by @${author.login} in ${url}_"

private fun CommentUi.reportUrl(): String {
    val content = url.encodeURLParameter()
    val report = "${author.login} (user)".encodeURLParameter()
    val host = url.substringAfter("://").substringBefore('/')
    return "https://$host/contact/report-content?content_url=$content&report=$report"
}
