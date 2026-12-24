package io.github.kuucheen.bettergithub.feature.profile.repos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LanguageDot
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.profile.StarButton
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ReposScreen(login: String, model: ReposModel = koinViewModel { parametersOf(login) }) {
    val navigator = LocalNavigator.current
    val filter by model.filter.collectAsStateWithLifecycle()
    val state by model.repositories.state.collectAsStateWithLifecycle()
    val ownerState by model.owner.state.collectAsStateWithLifecycle()
    val owner = ownerState.valueOrNull
    ShowMessages(model)
    Column {
        TopBar(titleWithCount("Repositories", state.totalCount), subtitle = login, onBack = navigator::back) {
            if (owner?.canCreate == true) IconButton(Octicons.Plus24, "New repository", { navigator.navigate(Route.NewRepo) })
        }
        PagedList(
            pager = model.repositories,
            key = { it.id },
            header = {
                item(key = "filter") {
                    SearchInput(
                        filter.query,
                        { text -> model.changeFilter { it.copy(query = text) } },
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        placeholder = "Find a repository…",
                    )
                    RepoFilterBar(filter, owner, model::changeFilter)
                    Divider()
                }
            },
            empty = { NoRepositories(login, filter, owner, onReset = { model.changeFilter { RepoFilter() } }) },
        ) { repo ->
            RepoRow(repo.summary, showOwner = false, trailing = { StarButton(repo.isStarred, { model.toggleStar(repo) }) })
        }
    }
}

@Composable
private fun RepoFilterBar(filter: RepoFilter, owner: RepoListOwner?, onChange: ((RepoFilter) -> RepoFilter) -> Unit) {
    var choosingLanguage by remember { mutableStateOf(false) }
    FilterBar {
        val types = RepoType.entries.filter { it != RepoType.Private || owner?.isOwn == true }
        ActionMenu(types.map { type -> MenuItem(type.title, selected = type == filter.type) { onChange { it.copy(type = type) } } }) { open ->
            FilterChip(if (filter.type == RepoType.All) "Type" else filter.type.title, filter.type != RepoType.All, open)
        }
        FilterChip(filter.language ?: "Language", filter.language != null, { choosingLanguage = true })
        ActionMenu(
            RepoSort.entries.map { sort ->
                val available = sort.qualifier != null || !filter.needsSearch
                MenuItem(
                    sort.title,
                    description = if (available) null else "Not available while searching",
                    selected = sort == filter.sort && available,
                    enabled = available,
                ) { onChange { it.copy(sort = sort) } }
            },
        ) { open -> FilterChip(if (filter.sort == RepoSort.Updated) "Sort" else "Sort: ${filter.sort.title}", filter.sort != RepoSort.Updated, open) }
    }
    if (choosingLanguage) {
        LanguagePanel(
            languages = owner?.languages,
            selected = filter.language,
            onSelect = { language -> onChange { it.copy(language = language) } },
            onDismiss = { choosingLanguage = false },
        )
    }
}

/** Lets the user pick one of the [languages], which are null while loading. Tapping the selected one removes the filter. */
@Composable
internal fun LanguagePanel(languages: List<LanguageOption>?, selected: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    SelectPanel(
        title = "Select language",
        items = languages.orEmpty(),
        selected = languages.orEmpty().filter { it.name == selected }.toSet(),
        onApply = { chosen -> onSelect(chosen.single().name.takeIf { it != selected }) },
        onDismiss = onDismiss,
        searchText = { it.name },
        multiSelect = false,
        loading = languages == null,
        placeholder = "Filter languages",
        emptyText = "No languages",
    ) { LanguageDot(it.name, it.color) }
}

@Composable
private fun NoRepositories(login: String, filter: RepoFilter, owner: RepoListOwner?, onReset: () -> Unit) {
    val navigator = LocalNavigator.current
    when {
        filter.isActive -> Blankslate("No repositories match", description = "$login doesn't have any repositories that match.", icon = Octicons.Repo24) {
            Button("Clear filter", onReset)
        }
        owner?.canCreate == true -> Blankslate("No repositories yet", icon = Octicons.Repo24) {
            Button("New repository", { navigator.navigate(Route.NewRepo) })
        }
        else -> Blankslate("$login doesn't have any public repositories yet", icon = Octicons.Repo24)
    }
}

internal fun titleWithCount(title: String, count: Int?) = if (count == null) title else "$title (${formatNumber(count)})"
