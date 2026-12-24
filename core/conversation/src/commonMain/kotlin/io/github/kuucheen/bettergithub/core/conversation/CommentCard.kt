package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.ReactionBar

/**
 * A comment with everything that can be done with it: reactions, checking off tasks, editing in place, hiding, deleting
 * and so on. Also shows the text of an issue, pull request or discussion itself.
 *
 * [menuItems] are put in front of the usual entries of the menu. [labels] appear next to the author, for example "Answer".
 * [footer] is drawn inside the card below the reactions, for example the replies of a discussion.
 * Without [bordered] the card has no frame and no header background, as in review threads.
 */
@Composable
fun CommentCard(
    comment: CommentUi,
    conversation: Conversation,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
    menuItems: List<MenuItem> = emptyList(),
    labels: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    var editing by rememberSaveable(comment.id) { mutableStateOf(false) }
    var revealed by rememberSaveable(comment.id, comment.isMinimized) { mutableStateOf(false) }
    val colors = PrimerTheme.colors
    val border = if (comment.viewerDidAuthor) colors.border.accentMuted else colors.border.default
    val frame = Modifier.clip(PrimerShape).background(colors.background.default).border(1.dp, border, PrimerShape)
    Column(modifier.fillMaxWidth().then(if (bordered) frame else Modifier)) {
        if (comment.isMinimized && !revealed) {
            MinimizedNote(comment, onShow = { revealed = true })
            return@Column
        }
        CommentHeader(comment, conversation, bordered, menuItems, labels, onEdit = { editing = true })
        if (bordered) Divider(color = if (comment.viewerDidAuthor) colors.border.accentMuted else colors.border.muted)
        val controller = conversation.comments
        if (editing && controller != null) {
            CommentEditor(comment, conversation, controller, onClose = { editing = false })
        } else {
            CommentBody(comment, conversation, Modifier.padding(horizontal = if (bordered) 16.dp else 0.dp, vertical = 12.dp))
        }
        footer?.invoke()
    }
}

@Composable
private fun CommentHeader(
    comment: CommentUi,
    conversation: Conversation,
    bordered: Boolean,
    menuItems: List<MenuItem>,
    labels: (@Composable () -> Unit)?,
    onEdit: () -> Unit,
) {
    val colors = PrimerTheme.colors
    val navigator = LocalNavigator.current
    val openAuthor = { navigator.openActor(comment.author) }
    val background = when {
        !bordered -> Modifier
        comment.viewerDidAuthor -> Modifier.background(colors.background.accentMuted)
        else -> Modifier.background(colors.background.muted)
    }
    Row(
        modifier = Modifier.fillMaxWidth().then(background).heightIn(min = 52.dp)
            .padding(start = if (bordered) 12.dp else 0.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(comment.author.avatarUrl, null, size = 32.dp, square = comment.author.hasSquareAvatar, onClick = openAuthor)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.author.displayName,
                    style = PrimerTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).clickable(onClick = openAuthor),
                )
                AuthorLabels(comment, conversation)
                labels?.invoke()
            }
            MutedCaption(comment.timeText())
        }
        if (comment.isPinned) Octicon(Octicons.Pin16, "Pinned", tint = colors.foreground.muted)
        CommentMenu(comment, conversation, menuItems, onEdit)
    }
}

/** At most two labels fit on a phone: what the person is in the repository, and whether they started the conversation. */
@Composable
private fun AuthorLabels(comment: CommentUi, conversation: Conversation) {
    if (comment.author.kind == ActorKind.Bot) Label("bot")
    comment.association.title?.let { Label(it) }
    val isSubject = comment.kind == CommentKind.Issue || comment.kind == CommentKind.PullRequest || comment.kind == CommentKind.Discussion
    if (!isSubject && comment.author.login == conversation.subjectAuthor) Label("Author")
}

private fun CommentUi.timeText(): String = buildString {
    append(createdAt.relativeTime())
    if (viaEmail) append(" via email")
    if (editedAt != null) append(if (editor == null || editor.login == author.login) " · edited" else " · edited by ${editor.displayName}")
}

@Composable
private fun CommentBody(comment: CommentUi, conversation: Conversation, modifier: Modifier) {
    val controller = conversation.comments
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (comment.bodyHtml.isBlank()) {
            Text(
                "No description provided.",
                style = PrimerTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = PrimerTheme.colors.foreground.muted,
            )
        } else {
            GitHubHtml(
                html = comment.bodyHtml,
                repo = conversation.repo,
                onTaskToggle = if (controller != null && comment.viewerCanUpdate) {
                    { index, checked -> controller.toggleTask(comment, index, checked) }
                } else {
                    null
                },
            )
        }
        val canReact = controller != null && comment.viewerCanReact
        if (canReact || comment.reactions.any { it.count > 0 }) {
            ReactionBar(comment.reactions, onToggle = if (canReact) { reaction -> controller.react(comment, reaction) } else null)
        }
    }
}

@Composable
private fun MinimizedNote(comment: CommentUi, onShow: () -> Unit) {
    val colors = PrimerTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().background(colors.background.muted).heightIn(min = 44.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Fold16, null, tint = colors.foreground.muted)
        val reason = comment.minimizedReason.orEmpty()
        Text(
            if (reason == "hidden") "This comment was hidden." else "This comment was marked as ${reason.replace('-', ' ')}.",
            Modifier.weight(1f),
            style = PrimerTheme.typography.bodySmall,
            color = colors.foreground.muted,
        )
        LinkText("Show", onShow, Modifier.padding(vertical = 10.dp))
    }
}
