package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.settings.graphql.SavedRepliesQuery
import org.koin.compose.viewmodel.koinViewModel

internal class SavedReply(val id: String, val title: String, val body: String)

internal class SavedRepliesModel(github: GitHubClient) : ScreenModel() {
    val replies: Pager<SavedReply> = pager(SavedReply::id) { cursor ->
        val page = github.query(SavedRepliesQuery(cursor)).viewer.savedReplies ?: return@pager Page.empty()
        Page(
            page.nodes.orEmpty().mapNotNull { node -> node?.let { SavedReply(it.id, it.title, it.body) } },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.totalCount,
        )
    }
}

/** GitHub's API can only read these, so they are written on the website. */
@Composable
internal fun SavedRepliesScreen(model: SavedRepliesModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val manage: () -> Unit = { navigator.webUrl(Route.SavedReplies)?.let(navigator::openInBrowser) }
    var opened by remember { mutableStateOf<SavedReply?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Saved replies", onBack = navigator::back) { IconButton(Octicons.LinkExternal16, "Manage on the website", manage, iconSize = 18.dp) }
        PagedList(
            pager = model.replies,
            key = { it.id },
            modifier = Modifier.weight(1f),
            empty = {
                Blankslate("No saved replies yet", description = "Reuse answers you give often. You can create them on the website.", icon = Octicons.Reply24) {
                    Button("Add on the website", manage, trailingIcon = Octicons.LinkExternal16)
                }
            },
        ) { reply ->
            ActionListItem(onClick = { opened = reply }) {
                Text(reply.title, style = PrimerTheme.typography.titleSmall)
                Text(
                    reply.body.trim(),
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    opened?.let { ReplySheet(it, onDismiss = { opened = null }) }
}

@Composable
private fun ReplySheet(reply: SavedReply, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    BottomSheet(onDismiss, title = reply.title) {
        SelectionContainer(Modifier.padding(16.dp)) { Text(reply.body.trim()) }
        Button(
            "Copy",
            {
                clipboard.setText(AnnotatedString(reply.body))
                toaster.show("Reply copied")
                onDismiss()
            },
            Modifier.fillMaxWidth().padding(16.dp),
            leadingIcon = Octicons.Copy16,
        )
    }
}
