package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.titleText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import org.koin.compose.koinInject

/** Finds one issue to connect with [issue]. Issues of other repositories can be entered as a link or as `owner/name#12`. */
@Composable
internal fun IssuePicker(title: String, issue: LinkedSubject, onDismiss: () -> Unit, onPick: (RelatedIssueUi) -> Unit) = SearchPicker(
    title = title,
    placeholder = "Search, or paste a link",
    emptyText = "No issues match",
    find = { text -> find(issue.repo, text).filter { it.id != issue.id } },
    onPick = onPick,
    onDismiss = onDismiss,
) { found ->
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StateIcon(found.subject.state, Modifier.padding(top = 2.dp))
        Column {
            Text(titleText(found.subject.title), style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${found.subject.repo}#${found.subject.number}",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

/** Chooses the repository an issue is moved to. GitHub only allows ones of the same owner. */
@Composable
internal fun TransferPicker(issue: LinkedSubject, onDismiss: () -> Unit, onPick: (TransferTarget) -> Unit) = SearchPicker(
    title = "Transfer to",
    placeholder = "Find a repository",
    emptyText = "${issue.repo.owner} has no other repositories you can move issues to",
    find = { text -> repositoriesOf(issue.repo.owner, text).filter { it.repo != issue.repo } },
    onPick = onPick,
    onDismiss = onDismiss,
) { target ->
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Octicon(if (target.isPrivate) Octicons.Lock16 else Octicons.Repo16, null, tint = PrimerTheme.colors.foreground.muted)
        Text("${target.repo}", style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}

/** A list of what GitHub finds for the text the user types. Tapping an entry chooses it and closes the list. */
@Composable
private fun <T : Any> SearchPicker(
    title: String,
    placeholder: String,
    emptyText: String,
    find: suspend IssueApi.(text: String) -> List<T>,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    itemContent: @Composable (T) -> Unit,
) {
    val github = koinInject<GitHubClient>()
    val api = remember(github) { IssueApi(github) }
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<T>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        loading = true
        if (text.isNotEmpty()) delay(TYPING_PAUSE)
        try {
            found = api.find(text)
            error = null
        } catch (e: GitHubException) {
            found = emptyList()
            error = e.message
        }
        loading = false
    }
    SelectPanel(
        title = title,
        items = found,
        selected = emptySet(),
        onApply = { chosen -> chosen.firstOrNull()?.let(onPick) },
        onDismiss = onDismiss,
        searchText = { "" },
        multiSelect = false,
        loading = loading && found.isEmpty(),
        placeholder = placeholder,
        emptyText = error ?: emptyText,
        onSearch = { text = it },
        itemContent = itemContent,
    )
}

private const val TYPING_PAUSE = 300L
