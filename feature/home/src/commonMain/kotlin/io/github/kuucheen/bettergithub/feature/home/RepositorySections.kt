package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route

private const val VISIBLE_RECENTS = 5

@Composable
fun FavoritesBox(model: HomeModel, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val favorites by model.favorites.collectAsStateWithLifecycle()
    BorderBox(modifier) {
        if (favorites.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text("Keep the repositories you need every day at hand.", Modifier.weight(1f), color = PrimerTheme.colors.foreground.muted)
                Button("Add", onEdit, leadingIcon = Octicons.Plus16)
            }
        } else {
            RepositoryEntries(favorites, model)
        }
    }
}

@Composable
fun RecentBox(model: HomeModel, modifier: Modifier = Modifier) {
    val recents by model.recentRepositories.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }
    BorderBox(modifier) {
        RepositoryEntries(if (expanded) recents else recents.take(VISIBLE_RECENTS), model, isRecent = true)
        if (recents.size > VISIBLE_RECENTS) {
            Divider()
            ShowMoreRow(if (expanded) "Show less" else "Show more", expanded) { expanded = !expanded }
        }
    }
}

@Composable
private fun RepositoryEntries(repos: List<RepoId>, model: HomeModel, isRecent: Boolean = false) {
    val details by model.details.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    repos.forEachIndexed { index, repo ->
        if (index > 0) Divider()
        RepositoryEntry(
            repo = repo,
            details = details[repo.key],
            isFavorite = favorites.any { it.key == repo.key },
            onToggleFavorite = { model.toggleFavorite(repo) },
            onForget = if (isRecent) ({ model.forgetRecent(repo) }) else null,
        )
    }
}

/** A repository with shortcuts to its parts. [onForget] removes it from the recently visited ones. */
@Composable
private fun RepositoryEntry(repo: RepoId, details: RepoDetails?, isFavorite: Boolean, onToggleFavorite: () -> Unit, onForget: (() -> Unit)?) {
    val navigator = LocalNavigator.current
    val items = listOfNotNull(
        MenuItem("Issues", Octicons.IssueOpened16) { navigator.navigate(Route.Issues(repo)) },
        MenuItem("Pull requests", Octicons.GitPullRequest16) { navigator.navigate(Route.Pulls(repo)) },
        MenuItem("Actions", Octicons.Play16) { navigator.navigate(Route.Actions(repo)) },
        MenuItem("New issue", Octicons.Plus16) { navigator.navigate(Route.NewIssue(repo)) },
        MenuItem(
            if (isFavorite) "Remove from favorites" else "Add to favorites",
            if (isFavorite) Octicons.BookmarkSlash16 else Octicons.Bookmark16,
            startsGroup = true,
            onClick = onToggleFavorite,
        ),
        onForget?.let { MenuItem("Remove from this list", Octicons.X16, onClick = it) },
    )
    ActionMenu(items) { open ->
        RepoNameRow(
            repo = details?.summary?.repo ?: repo,
            details = details?.summary,
            onClick = { navigator.navigate(Route.Repo(repo)) },
            onLongClick = open,
            trailing = { KebabButton(open, Modifier.offset(x = 12.dp), contentDescription = "Shortcuts of $repo") },
        )
    }
}
