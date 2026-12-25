package io.github.kuucheen.bettergithub.feature.profile.stars

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.profile.RepoItem
import io.github.kuucheen.bettergithub.feature.profile.StarButton
import io.github.kuucheen.bettergithub.feature.profile.repos.LanguagePanel
import io.github.kuucheen.bettergithub.feature.profile.repos.titleWithCount
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Everything [login] starred, and the lists they made of it. */
@Composable
fun StarsScreen(
    login: String,
    model: StarredReposModel = koinViewModel { parametersOf(StarSource.All(login)) },
    listsModel: StarListsModel = koinViewModel { parametersOf(login) },
) {
    val navigator = LocalNavigator.current
    val progress by model.progress.collectAsStateWithLifecycle()
    val listsState by listsModel.lists.state.collectAsStateWithLifecycle()
    val lists = listsState.valueOrNull
    val running by listsModel.running.collectAsStateWithLifecycle()
    var isCreating by remember { mutableStateOf(false) }
    LaunchedEffect(listsModel) { listsModel.onOpen() }
    ShowMessages(model)
    ShowMessages(listsModel)
    Column {
        TopBar(titleWithCount("Stars", progress.total), subtitle = login, onBack = navigator::back)
        StarredRepos(
            model = model,
            canUseLists = lists?.isOwn == true,
            empty = "$login doesn't have any starred repositories yet",
            onListChanged = { _, _, _ -> listsModel.lists.refresh() },
        ) { if (lists != null) StarListCards(login, lists, onCreate = { isCreating = true }) }
    }
    if (isCreating) {
        StarListDialog(null, SAVE_LIST in running, onDismiss = { isCreating = false }) { name, description, isPrivate ->
            listsModel.create(name, description, isPrivate) { isCreating = false }
        }
    }
}

/** The repositories in one list. [name] is shown until the list has loaded. */
@Composable
fun StarListScreen(
    login: String,
    listId: String,
    name: String,
    model: StarredReposModel = koinViewModel { parametersOf(StarSource.OneList(listId)) },
    listModel: StarListModel = koinViewModel { parametersOf(listId) },
) {
    val navigator = LocalNavigator.current
    val progress by model.progress.collectAsStateWithLifecycle()
    val state by listModel.list.state.collectAsStateWithLifecycle()
    val (list, isOwn) = state.valueOrNull ?: (null to false)
    ShowMessages(model)
    ShowMessages(listModel)
    Column {
        TopBar(titleWithCount(list?.name ?: name, progress.total), subtitle = login, onBack = navigator::back) {
            if (list != null && isOwn) StarListMenu(list, listModel)
        }
        StarredRepos(
            model = model,
            canUseLists = isOwn,
            empty = "This list is empty",
            onListChanged = { repo, changed, contained -> if (changed.id == listId && !contained) model.removeFromList(repo) },
        ) {
            if (!list?.description.isNullOrBlank()) {
                Text(
                    list.description,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
    }
}

@Composable
private fun StarListMenu(list: StarList, model: StarListModel) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var isEditing by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    ActionMenu(
        listOf(
            MenuItem("Edit list", Octicons.Pencil16) { isEditing = true },
            MenuItem("Delete list", Octicons.Trash16, danger = true) { isDeleting = true },
        ),
    ) { open -> KebabButton(open) }
    if (isEditing) {
        StarListDialog(list, SAVE_LIST in running, onDismiss = { isEditing = false }) { name, description, isPrivate ->
            model.change(name, description, isPrivate) { isEditing = false }
        }
    }
    if (isDeleting) {
        ConfirmDialog(
            title = "Delete ${list.name}?",
            text = "The repositories in it stay starred.",
            confirmText = "Delete list",
            danger = true,
            onConfirm = { model.delete(navigator::back) },
            onDismiss = { isDeleting = false },
        )
    }
}

/** Searchable stars. [above] is shown over the search field, and [canUseLists] offers to sort the repositories into lists. */
@Composable
private fun StarredRepos(
    model: StarredReposModel,
    canUseLists: Boolean,
    empty: String,
    onListChanged: (repo: RepoItem, list: StarList, contained: Boolean) -> Unit,
    above: @Composable () -> Unit,
) {
    val filter by model.filter.collectAsStateWithLifecycle()
    var sorted by remember { mutableStateOf<RepoItem?>(null) }
    PagedList(
        pager = model.repositories,
        key = { it.id },
        header = {
            item(key = "above") { above() }
            item(key = "filter") {
                SearchInput(
                    filter.query,
                    { text -> model.changeFilter { it.copy(query = text) } },
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    placeholder = "Search stars",
                )
                StarFilterBar(filter, model)
                Divider()
            }
        },
        empty = {
            if (filter.isActive) {
                Blankslate("No stars match", icon = Octicons.Star24) { Button("Clear filter", { model.changeFilter { StarFilter() } }) }
            } else {
                Blankslate(empty, icon = Octicons.Star24)
            }
        },
    ) { repo ->
        RepoRow(
            repo.summary,
            trailing = {
                Column {
                    StarButton(repo.isStarred, { model.toggleStar(repo) })
                    if (canUseLists) IconButton(Octicons.ListUnordered16, "Add to list", { sorted = repo }, iconSize = 16.dp)
                }
            },
        )
    }
    sorted?.let { repo -> RepoListsSheet(repo, onDismiss = { sorted = null }) { list, contained -> onListChanged(repo, list, contained) } }
}

@Composable
private fun StarFilterBar(filter: StarFilter, model: StarredReposModel) {
    val progress by model.progress.collectAsStateWithLifecycle()
    val languages by model.languages.collectAsStateWithLifecycle()
    var isChoosingLanguage by remember { mutableStateOf(false) }
    FilterBar {
        FilterChip(filter.language ?: "Language", filter.language != null, { isChoosingLanguage = true })
        ActionMenu(StarSort.entries.map { sort -> MenuItem(sort.title, selected = sort == filter.sort) { model.changeFilter { it.copy(sort = sort) } } }) { open ->
            FilterChip(if (filter.sort == StarSort.Added) "Sort" else "Sort: ${filter.sort.title}", filter.sort != StarSort.Added, open)
        }
        val total = progress.total
        if (filter.isActive && total != null && progress.loaded < total) {
            Text(
                "Searched ${formatNumber(progress.loaded)} of ${formatNumber(total)}",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
    if (isChoosingLanguage) {
        LanguagePanel(languages, filter.language, { language -> model.changeFilter { it.copy(language = language) } }, { isChoosingLanguage = false })
    }
}
