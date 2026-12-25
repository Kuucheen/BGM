package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The comments of a gist with the box for a new one below. [onCountChange] gets 1 and -1 when one is added or deleted. */
@Composable
internal fun GistComments(gist: GistDetails, onCountChange: (Int) -> Unit) {
    val model = koinViewModel<GistCommentsModel> { parametersOf(gist.name) }
    val order by model.order.collectAsStateWithLifecycle()
    var writing by rememberSaveable { mutableStateOf(false) }
    var text by remember { mutableStateOf(model.draft) }
    val changeText = { value: String ->
        text = value
        model.draft = value
    }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        PagedList(
            pager = model.comments,
            key = { it.id },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            dividers = false,
            header = { if (gist.comments > 1) item(key = "order") { CommentsHeader(gist.comments, order, model::sortBy) } },
            empty = { Blankslate("No comments yet", icon = Octicons.Comment24) },
        ) { comment ->
            CommentCard(
                comment = comment,
                gist = gist,
                model = model,
                onQuote = {
                    changeText(listOf(text.trimEnd(), quoted(comment.body)).filter { it.isNotEmpty() }.joinToString("\n\n"))
                    writing = true
                },
                onDeleted = { onCountChange(-1) },
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        Divider()
        if (writing) {
            Composer(text, changeText, model, onClose = { writing = false }) {
                text = ""
                writing = false
                onCountChange(1)
            }
        } else {
            ClosedComposer(text) { writing = true }
        }
    }
}

@Composable
private fun CommentsHeader(count: Int, order: CommentOrder, onSort: (CommentOrder) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(plural(count, "comment"), Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
        val items = CommentOrder.entries.map { MenuItem(it.title, selected = it == order) { onSort(it) } }
        ActionMenu(items) { open -> Button(order.title, open, variant = ButtonVariant.Invisible, trailingIcon = Octicons.TriangleDown16) }
    }
}

@Composable
private fun CommentCard(
    comment: GistComment,
    gist: GistDetails,
    model: GistCommentsModel,
    onQuote: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    var editing by rememberSaveable(comment.id) { mutableStateOf(false) }
    var revealed by rememberSaveable(comment.id) { mutableStateOf(false) }
    if (comment.hiddenBecause != null && !revealed) {
        HiddenComment(comment.hiddenBecause, onShow = { revealed = true }, modifier)
        return
    }
    BorderBox(
        modifier = modifier,
        header = {
            val openAuthor = { navigator.navigate(Route.User(comment.author.login)) }
            Avatar(comment.author.avatarUrl, null, size = 32.dp, onClick = openAuthor)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        comment.author.login,
                        Modifier.weight(1f, fill = false).clickable(onClick = openAuthor),
                        style = PrimerTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (comment.author.login == gist.owner.login) Label("Author")
                }
                Text(
                    comment.createdAt.relativeTime() + if (comment.editedAt != null) " · edited" else "",
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            CommentMenu(comment, gist, model, onQuote, onEdit = { editing = true }, onDeleted)
        },
    ) {
        if (editing) {
            CommentEditor(comment, model, onClose = { editing = false })
        } else {
            SelectionContainer { GitHubHtml(comment.html, Modifier.fillMaxWidth().padding(16.dp)) }
        }
    }
}

@Composable
private fun HiddenComment(reason: String, onShow: () -> Unit, modifier: Modifier) {
    BorderBox(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(
                "This comment was marked as ${reason.replace('-', ' ')}.",
                Modifier.weight(1f),
                style = PrimerTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = PrimerTheme.colors.foreground.muted,
            )
            LinkText("Show", onShow, Modifier.padding(vertical = 10.dp))
        }
    }
}

@Composable
private fun CommentMenu(
    comment: GistComment,
    gist: GistDetails,
    model: GistCommentsModel,
    onQuote: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
) {
    val copy = rememberCopy()
    var askDelete by remember { mutableStateOf(false) }
    val items = buildList {
        add(MenuItem("Copy link", Octicons.Link16) { copy("${gist.webUrl}#gistcomment-${comment.id}", "Link copied") })
        add(MenuItem("Copy Markdown", Octicons.Copy16) { copy(comment.body, "Markdown copied") })
        add(MenuItem("Quote reply", Octicons.Quote16, onClick = onQuote))
        if (comment.canUpdate) add(MenuItem("Edit", Octicons.Pencil16, startsGroup = true, onClick = onEdit))
        if (comment.canDelete) {
            add(MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = !comment.canUpdate) { askDelete = true })
        }
    }
    ActionMenu(items) { open -> KebabButton(open, contentDescription = "Comment actions") }
    if (askDelete) {
        ConfirmDialog(
            title = "Delete comment",
            text = "Are you sure you want to delete this comment? This can't be undone.",
            confirmText = "Delete",
            onConfirm = { model.delete(comment, onDeleted) },
            onDismiss = { askDelete = false },
            danger = true,
        )
    }
}

@Composable
private fun CommentEditor(comment: GistComment, model: GistCommentsModel, onClose: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    var text by rememberSaveable(comment.id) { mutableStateOf(comment.body) }
    val saving = GistCommentsModel.SAVE in running
    Column(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp)) {
        MarkdownEditor(text, { text = it }, enabled = !saving)
        Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
            Button("Cancel", onClose, enabled = !saving)
            Button(
                text = "Update comment",
                onClick = { model.update(comment, text, onClose) },
                variant = ButtonVariant.Primary,
                enabled = text.isNotBlank() && text != comment.body,
                loading = saving,
            )
        }
    }
}

@Composable
private fun ClosedComposer(draft: String, onOpen: () -> Unit) {
    val colors = PrimerTheme.colors
    Row(
        Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(PrimerShape)
            .background(colors.background.muted)
            .border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClickLabel = "Leave a comment", onClick = onOpen)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Text(
            draft.trim().lineSequence().first().ifEmpty { "Leave a comment" },
            Modifier.weight(1f),
            style = PrimerTheme.typography.bodyMedium,
            color = if (draft.isBlank()) colors.foreground.muted else colors.foreground.default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (draft.isNotBlank()) Label("Draft", variant = LabelVariant.Attention)
    }
}

@Composable
private fun Composer(text: String, onChange: (String) -> Unit, model: GistCommentsModel, onClose: () -> Unit, onAdded: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    val sending = GistCommentsModel.SAVE in running
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    Column(Modifier.navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Add a comment", Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
            IconButton(Octicons.ChevronDown16, "Close editor", onClose)
        }
        // On small screens the editor gets what the keyboard and the button leave over.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            MarkdownEditor(text, onChange, minLines = 4, enabled = !sending)
        }
        Button(
            text = "Comment",
            onClick = { model.add(text, onAdded) },
            modifier = Modifier.align(Alignment.End).padding(top = 8.dp),
            variant = ButtonVariant.Primary,
            enabled = text.isNotBlank(),
            loading = sending,
        )
    }
}

/** The text as a Markdown quotation, followed by an empty line for the answer. */
internal fun quoted(markdown: String): String =
    markdown.trim().lines().joinToString("\n") { if (it.isBlank()) ">" else "> $it" } + "\n\n"
