package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.graphql.SavedRepliesQuery
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import org.koin.compose.koinInject

/** Lets people choose one of the replies they saved in their settings on github.com. */
@Composable
internal fun SavedReplies(onDismiss: () -> Unit, onSelect: (body: String) -> Unit) {
    val github = koinInject<GitHubClient>()
    var attempt by remember { mutableIntStateOf(0) }
    var replies by remember { mutableStateOf<List<SavedRepliesQuery.Node>?>(null) }
    var error by remember { mutableStateOf<GitHubException?>(null) }
    LaunchedEffect(attempt) {
        error = null
        try {
            replies = github.query(SavedRepliesQuery()).viewer.savedReplies?.nodes.orEmpty().filterNotNull()
        } catch (e: GitHubException) {
            error = e
        }
    }
    BottomSheet(onDismiss, title = "Saved replies") {
        val failure = error
        val loaded = replies
        when {
            failure != null -> ErrorState(failure, onRetry = { attempt++ })
            loaded == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { Spinner() }
            loaded.isEmpty() -> Blankslate(
                "No saved replies",
                description = "You can create them in your settings on github.com.",
                icon = Octicons.Reply24,
            )
            else -> loaded.forEach { reply ->
                val firstLine = reply.body.lineSequence().firstOrNull { it.isNotBlank() }
                ActionListItem(reply.title, description = firstLine, onClick = { onSelect(reply.body) })
            }
        }
    }
}
