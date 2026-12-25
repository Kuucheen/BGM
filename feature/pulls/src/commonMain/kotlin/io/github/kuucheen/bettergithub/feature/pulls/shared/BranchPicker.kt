package io.github.kuucheen.bettergithub.feature.pulls.shared

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.pulls.graphql.HeadBranchesQuery
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** Chooses a branch of [repo]. The search runs on GitHub, because repositories can have thousands of them. */
@Composable
fun BranchPicker(repo: RepoId, selected: String?, onSelect: (String) -> Unit, onDismiss: () -> Unit, title: String = "Choose a branch") {
    val github = koinInject<GitHubClient>()
    var search by remember { mutableStateOf("") }
    var branches by remember(repo) { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repo, search) {
        if (search.isNotEmpty()) delay(300.milliseconds)
        try {
            branches = github.query(HeadBranchesQuery(repo.owner, repo.name, search.trim().ifEmpty { null }))
                .repository?.refs?.nodes.orEmpty().mapNotNull { it?.name }
            error = null
        } catch (e: GitHubException) {
            error = e.message
            branches = emptyList()
        }
    }
    val items = if (search.isEmpty()) (listOfNotNull(selected) + branches.orEmpty()).distinct() else branches.orEmpty()
    SelectPanel(
        title = title,
        items = items,
        selected = setOfNotNull(selected),
        onApply = { choice -> choice.firstOrNull()?.takeIf { it != selected }?.let(onSelect) },
        onDismiss = onDismiss,
        searchText = { it },
        multiSelect = false,
        loading = branches == null,
        placeholder = "Find a branch",
        emptyText = error ?: "No branches match",
        onSearch = { search = it },
    ) { Text(it, style = PrimerTheme.typography.codeInline, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
}
