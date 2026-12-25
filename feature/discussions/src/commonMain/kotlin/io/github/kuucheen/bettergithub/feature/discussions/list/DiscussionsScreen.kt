package io.github.kuucheen.bettergithub.feature.discussions.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.discussions.CategoryEmoji
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The discussions of a repository, or only those in the category with the slug [category]. */
@Composable
fun DiscussionsScreen(repo: RepoId, category: String?) {
    val start = remember(repo, category) { DiscussionListStart(repo, DiscussionFilters(category = category)) }
    val model = koinViewModel<DiscussionListModel> { parametersOf(start) }
    val navigator = LocalNavigator.current
    val filters by model.filters.collectAsStateWithLifecycle()
    val state by model.overview.state.collectAsStateWithLifecycle()
    val overview = state.valueOrNull
    ShowMessages(model)
    RepoScaffold(
        repo = repo,
        tab = RepoTab.Discussions,
        actions = {
            if (overview != null && overview.isEnabled && !overview.isArchived) {
                IconButton(Octicons.Plus24, "New discussion", { navigator.navigate(Route.NewDiscussion(repo, filters.category)) })
            }
        },
    ) {
        if (overview?.isEnabled == false) {
            Blankslate(
                "Discussions are turned off",
                description = "Maintainers can turn them on in the settings of the repository.",
                icon = Octicons.CommentDiscussion24,
            )
        } else {
            DiscussionList(model, repo, overview?.categories.orEmpty()) {
                overview?.categories?.firstOrNull { it.slug == filters.category }?.let { chosen ->
                    item(key = "category") { CategoryHeader(chosen) }
                }
                if (!overview?.pinned.isNullOrEmpty() && filters.isDefault) {
                    item(key = "pinned") {
                        PinnedDiscussions(overview.pinned, { navigator.navigate(it.route) }, Modifier.padding(top = 4.dp, bottom = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryHeader(category: CategoryUi) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
        CategoryEmoji(category.emoji, size = 28.dp)
        Column {
            Text(category.name, style = PrimerTheme.typography.titleMedium)
            category.description?.let {
                Text(it, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}

/** The viewer's discussions in all repositories, like github.com/discussions. */
@Composable
fun MyDiscussionsScreen() {
    val start = remember { DiscussionListStart(null, DiscussionFilters.forMine(MyDiscussions.Created)) }
    val model = koinViewModel<DiscussionListModel> { parametersOf(start) }
    val navigator = LocalNavigator.current
    val filters by model.filters.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar("Discussions", onBack = navigator::back, divider = false)
        UnderlineNav(
            tabs = MyDiscussions.entries.map { NavTab(it.title) },
            selectedIndex = MyDiscussions.entries.indexOf(filters.mine),
            onSelect = { model.filter(filters.copy(mine = MyDiscussions.entries[it], author = null)) },
        )
        DiscussionList(model, repo = null, categories = emptyList()) {}
    }
}

/** Search, filters and the list itself. [highlights] stand between the filters and the list. */
@Composable
private fun DiscussionList(
    model: DiscussionListModel,
    repo: RepoId?,
    categories: List<CategoryUi>,
    highlights: LazyListScope.() -> Unit,
) {
    val navigator = LocalNavigator.current
    val filters by model.filters.collectAsStateWithLifecycle()
    val text by model.text.collectAsStateWithLifecycle()
    val state by model.discussions.state.collectAsStateWithLifecycle()
    PagedList(
        pager = model.discussions,
        key = { it.id },
        header = {
            item(key = "search") {
                SearchInput(
                    query = text,
                    onQueryChange = model::type,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
                    placeholder = "Search discussions",
                    onSearch = model::search,
                )
            }
            item(key = "filters") {
                val authors = remember(state.items) { state.items.map { it.author }.distinctBy { it.login } }
                DiscussionFilterBar(repo, filters, categories, authors, model::filter)
            }
            highlights()
            item(key = "sort") {
                DiscussionSortRow(filters, state.totalCount, model::filter)
                Divider()
            }
        },
        empty = { NoDiscussions(filters) },
    ) { discussion ->
        DiscussionRow(
            discussion = discussion,
            onClick = { navigator.navigate(discussion.route) },
            showRepo = repo == null,
            onLabelClick = { label: LabelUi -> model.filter(filters.copy(labels = (filters.labels + label).distinctBy { it.id })) }
                .takeIf { repo != null },
        )
    }
}

@Composable
private fun NoDiscussions(filters: DiscussionFilters) = Blankslate(
    title = if (filters.isDefault) "There are no discussions yet" else "No results",
    description = "Nothing matches your search. Try fewer or different filters.".takeIf { !filters.isDefault },
    icon = Octicons.CommentDiscussion24,
)
