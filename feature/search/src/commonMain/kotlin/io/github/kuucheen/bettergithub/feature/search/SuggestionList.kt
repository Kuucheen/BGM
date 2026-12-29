package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.complete
import io.github.kuucheen.bettergithub.feature.search.query.completionsOf
import io.github.kuucheen.bettergithub.feature.search.query.filtersFor
import io.github.kuucheen.bettergithub.feature.search.query.typeOf
import org.koin.compose.koinInject

private const val RECENT_MATCHES = 3

internal val repositoryTypes = listOf(
    SearchType.Code, SearchType.Issues, SearchType.PullRequests, SearchType.Discussions, SearchType.Commits,
)

private val examples = listOf(
    "Pull requests waiting for your review" to "is:pr is:open review-requested:@me",
    "Open issues you are involved in" to "is:issue is:open involves:@me",
    "Popular Kotlin repositories" to "language:Kotlin stars:>1000 sort:updated-desc",
    "Code in one folder of a repository" to "auth repo:cli/cli path:pkg/cmd language:Go",
)

/** What is shown while typing. [onFill] changes the text without searching for it. */
@Composable
fun SuggestionList(
    text: String,
    model: SuggestionsModel,
    onSearch: (String, SearchType?) -> Unit,
    onFill: (String) -> Unit,
    onRemoveSaved: (SavedSearch) -> Unit,
) {
    val repositories by model.recentRepositories.collectAsStateWithLifecycle()
    val recent by model.recentSearches.collectAsStateWithLifecycle()
    var clearing by rememberSaveable { mutableStateOf(false) }
    val saved by model.savedSearches.collectAsStateWithLifecycle()
    val found by model.suggestions.collectAsStateWithLifecycle()
    val today = rememberToday()
    val query = remember(text) { SearchQuery.parse(text) }
    val reference = query.numberedReference()
    val completions = remember(text, today) {
        val type = typeOf(query)
        completionsOf(text, type, (listOfNotNull(type) + SearchType.entries).distinct().flatMap { filtersFor(it, today) })
    }
    if (clearing) {
        ConfirmDialog(
            title = "Clear recent searches?",
            text = "This removes your search history for this account on this device. Saved searches will stay.",
            confirmText = "Clear history",
            danger = true,
            onConfirm = model::forgetSearches,
            onDismiss = { clearing = false },
        )
    }
    val listState = key(text) { rememberLazyListState() }
    LazyColumn(Modifier.fillMaxSize().imePadding(), listState) {
        if (query.isBlank) {
            recentRepositories(repositories, onFill)
            searches("Saved searches", saved, Octicons.Bookmark16, onSearch, onFill, onRemoveSaved)
            searches("Recent searches", recent, Octicons.History16, onSearch, onFill, model::forgetSearch) { clearing = true }
            examples(onSearch)
        } else {
            if (reference != null) {
                val subject = found.subject?.takeIf { "${it.repo}#${it.number}" == reference }
                if (subject != null) item(key = "subject") { SubjectSuggestion(subject) }
                else if (found.loading) loading()
            }
            items(completions, key = { "completion:$it" }) { completion ->
                ActionListItem(completion, icon = Octicons.Filter16, iconTint = PrimerTheme.colors.foreground.muted, onClick = { onFill(complete(text, completion)) })
            }
            item(key = "search") { SearchActions(text, query, onSearch) }
            val matching = (saved + recent).distinct().filter {
                it.query != text.trim() && it.query.contains(text.trim(), ignoreCase = true)
            }.take(RECENT_MATCHES)
            items(matching, key = { "match:${it.serialize()}" }) {
                SearchRow(it, if (it in saved) Octicons.Bookmark16 else Octicons.History16, { onSearch(it.query, it.type) }, onFill)
            }
            if (reference == null && query.value("repo") == null) jumpTo(found)
        }
    }
}

private fun LazyListScope.recentRepositories(names: List<String>, onFill: (String) -> Unit) {
    val repos = names.distinctBy { it.lowercase() }.mapNotNull(RepoId::parse).take(RECENT_MATCHES)
    if (repos.isEmpty()) return
    item(key = "jump") { SectionHeader("Jump to") }
    items(repos, key = { "jump:$it" }) { repo ->
        val navigator = LocalNavigator.current
        ActionListItem(
            onClick = { navigator.navigate(Route.Repo(repo)) },
            leading = { Octicon(Octicons.Repo16, null, tint = PrimerTheme.colors.foreground.muted) },
            trailing = {
                IconButton(
                    Octicons.Search16, "Search in $repo", { onFill("repo:$repo ") },
                    Modifier.offset(x = 12.dp), iconSize = 16.dp,
                )
            },
        ) {
            Text("$repo", maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
    }
}

private fun LazyListScope.searches(
    title: String,
    searches: List<SavedSearch>,
    icon: ImageVector,
    onSearch: (String, SearchType?) -> Unit,
    onFill: (String) -> Unit,
    onRemove: (SavedSearch) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    if (searches.isEmpty()) return
    item(key = title) {
        SectionHeader(title) {
            if (onClear != null) LinkText("Clear", onClear, Modifier.heightIn(min = 44.dp).wrapContentHeight())
        }
    }
    items(searches, key = { "$title:${it.serialize()}" }) { search ->
        SearchRow(search, icon, { onSearch(search.query, search.type) }, onFill, onRemove = { onRemove(search) })
    }
}

private fun LazyListScope.examples(onSearch: (String, SearchType?) -> Unit) {
    item(key = "examples") { SectionHeader("Try") }
    items(examples, key = { it.first }) { (description, query) ->
        ActionListItem(onClick = { onSearch(query, null) }, leading = { Octicon(Octicons.LightBulb16, null, tint = PrimerTheme.colors.foreground.muted) }) {
            Text(description)
            Text(query, style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SearchRow(
    search: SavedSearch,
    icon: ImageVector,
    onClick: () -> Unit,
    onFill: (String) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    val muted = PrimerTheme.colors.foreground.muted
    val alignment = Modifier.offset(x = 12.dp)
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, null, tint = muted) },
        trailing = {
            Row(alignment) {
                IconButton(Octicons.ArrowUpLeft16, "Edit ${search.query}", { onFill(search.query) }, iconSize = 16.dp)
                if (onRemove != null) IconButton(Octicons.X16, "Remove ${search.query}", onRemove, iconSize = 16.dp)
            }
        },
    ) {
        Text(search.query, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (search.type != null) Text(search.type.title, style = PrimerTheme.typography.caption, color = muted)
    }
}

/** Ways to search for the text itself: in the current repository, everywhere, or for one type only. */
@Composable
private fun SearchActions(text: String, query: SearchQuery, onSearch: (String, SearchType?) -> Unit) {
    val navigator = LocalNavigator.current
    val host = koinInject<GitHubClient>().host.name
    val url = text.trim()
    if (GitHubLinks.parse(url, host) != null) {
        ActionListItem("Open $url", icon = Octicons.Link16, onClick = { navigator.openUrl(url) })
    }
    val repo = query.value("repo")
    if (repo != null) {
        val rest = query.without("repo").toString()
        val target = RepoId.parse(repo)
        if (rest.isEmpty() && target != null) {
            RepositoryShortcuts(target)
            return
        }
        SearchAction(rest, "In $repo", Octicons.Repo16) { onSearch(text, null) }
        SearchAction(rest, "In all of GitHub", Octicons.Search16) { onSearch(rest, null) }
    } else {
        SearchAction(text.trim(), "Search all of GitHub", Octicons.Search16) { onSearch(text, null) }
    }
    FilterBar {
        val types = if (repo == null) SearchType.entries else repositoryTypes
        types.forEach { type ->
            FilterChip(type.title, active = false, onClick = { onSearch(text, type) }, icon = type.icon, dropdown = false)
        }
    }
    Divider()
}

@Composable
private fun RepositoryShortcuts(repo: RepoId) {
    val navigator = LocalNavigator.current
    SectionHeader("Search in $repo")
    Text(
        "Enter keywords to search code or type # followed by an issue or pull request number.",
        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
        style = PrimerTheme.typography.bodySmall,
        color = PrimerTheme.colors.foreground.muted,
    )
    Divider()
    ActionListItem("Go to file", icon = Octicons.File16, onClick = { navigator.navigate(Route.FindFile(repo)) })
    ActionListItem("Issues", icon = Octicons.IssueOpened16, onClick = { navigator.navigate(Route.Issues(repo)) })
    ActionListItem("Pull requests", icon = Octicons.GitPullRequest16, onClick = { navigator.navigate(Route.Pulls(repo)) })
    ActionListItem("Commits", icon = Octicons.GitCommit16, onClick = { navigator.navigate(Route.Commits(repo)) })
    ActionListItem("Open $repo", icon = Octicons.Repo16, onClick = { navigator.navigate(Route.Repo(repo)) })
    Divider()
}

@Composable
private fun SearchAction(text: String, scope: String, icon: ImageVector, onClick: () -> Unit) {
    if (text.isEmpty()) return
    ActionListItem(onClick = onClick, leading = { Octicon(icon, null, tint = PrimerTheme.colors.foreground.muted) }) {
        Text(text, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(scope, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
}

private fun LazyListScope.jumpTo(found: Suggestions) {
    if (found.repositories.isNotEmpty()) {
        item(key = "repositories") { SectionHeader("Repositories") }
        items(found.repositories, key = { "repository:${it.repo}" }) { RepositorySuggestion(it) }
    }
    if (found.people.isNotEmpty()) {
        item(key = "people") { SectionHeader("People and organizations") }
        items(found.people, key = { "person:${it.login}" }) { PersonSuggestion(it) }
    }
    if (found.loading && found.repositories.isEmpty()) loading()
}

private fun LazyListScope.loading() {
    item(key = "loading") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) } }
}

@Composable
private fun SubjectSuggestion(subject: NumberedSubject) {
    val navigator = LocalNavigator.current
    ActionListItem(
        text = subject.title,
        description = "Jump to ${subject.repo}#${subject.number}",
        icon = if (subject.isPull) Octicons.GitPullRequest16 else Octicons.IssueOpened16,
        onClick = { navigator.navigate(if (subject.isPull) Route.Pull(subject.repo, subject.number) else Route.Issue(subject.repo, subject.number)) },
    )
}

/** One line for each repository, so that many fit above the keyboard. */
@Composable
fun RepositorySuggestion(repo: RepoSummary, onClick: (() -> Unit)? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = onClick ?: { navigator.navigate(Route.Repo(repo.repo)) },
        leading = { Avatar(repo.ownerAvatarUrl, null, size = 24.dp, square = true) },
        trailing = { if (repo.stars > 0) IconText(formatCount(repo.stars), Octicons.Star16) },
    ) {
        Text("${repo.repo}", maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}

@Composable
fun PersonSuggestion(user: UserSummary, onClick: (() -> Unit)? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = onClick ?: { navigator.navigate(Route.User(user.login)) },
        leading = { Avatar(user.avatarUrl, null, size = 24.dp, square = user.isOrganization) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(user.login, maxLines = 1)
            if (!user.name.isNullOrBlank()) Text(user.name.orEmpty(), color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
