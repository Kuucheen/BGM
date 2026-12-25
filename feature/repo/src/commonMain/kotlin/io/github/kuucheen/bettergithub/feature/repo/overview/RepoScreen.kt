package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The start page of a repository: what it is, its files and its README. */
@Composable
fun RepoScreen(repo: RepoId, model: RepoModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val overview by model.overview.state.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val loaded = overview.valueOrNull
    ShowMessages(model)
    LaunchedEffect(model) { model.checkForCommits() }
    LaunchedEffect(loaded?.id()) {
        // Renamed and transferred repositories continue under their new name, as github.com redirects to it.
        val current = loaded?.id()
        if (current != null && !"$current".equals("$repo", ignoreCase = true)) navigator.replace(Route.Repo(current))
    }
    val isFavorite = "${loaded?.id()}" in favorites
    RepoScaffold(
        repo = repo,
        tab = RepoTab.Code,
        menu = if (loaded == null) emptyList() else repoMenu(loaded, isFavorite, onToggleFavorite = { model.toggleFavorite(loaded.id()) }),
    ) {
        when (val state = overview) {
            LoadState.Loading -> RepoPlaceholder()
            is LoadState.Failed -> ErrorState(state.error, model::refresh)
            is LoadState.Loaded -> Refreshable(state.refreshing, model::refresh) { RepoContent(state.value, model) }
        }
    }
}

@Composable
private fun repoMenu(repository: RepoOverviewQuery.Repository, isFavorite: Boolean, onToggleFavorite: () -> Unit): List<MenuItem> {
    val navigator = LocalNavigator.current
    val repo = repository.id()
    return listOf(
        MenuItem(
            if (isFavorite) "Remove from favorites" else "Add to favorites",
            if (isFavorite) Octicons.BookmarkSlash16 else Octicons.Bookmark16,
            onClick = onToggleFavorite,
        ),
        MenuItem("Activity", Octicons.Pulse16) { navigator.navigate(Route.Activity(repo)) },
        MenuItem("Used by", Octicons.PackageDependents16, description = "Opens in the browser") {
            navigator.openInBrowser("${repository.url}/network/dependents")
        },
        MenuItem("Report repository", Octicons.Report16, description = "Opens in the browser") {
            val host = repository.url.removeSuffix("/$repo")
            navigator.openInBrowser("$host/contact/report-content?content_url=${repository.url}&report=${repo.owner}+%28user%29")
        },
    )
}

@Composable
private fun RepoContent(repository: RepoOverviewQuery.Repository, model: RepoModel) {
    val repo = repository.id()
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    val details by model.details.state.collectAsStateWithLifecycle()
    val ref by model.ref.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val documents = documents(repo, repository, details.valueOrNull)
    var selectedTitle by rememberSaveable { mutableStateOf(documents.first().title) }
    val selected = documents.firstOrNull { it.title == selectedTitle } ?: documents.first()
    val upstream = upstreamOf(repository, ref)
    if (repository.isEmpty) {
        LazyColumn(Modifier.fillMaxSize(), listState) {
            top(repository, details.valueOrNull, model)
            item(key = "setup") { SetupGuide(repository, canWrite) }
            item(key = "about") { AboutSection(repository, details.valueOrNull, model) }
        }
        return
    }
    val document = rememberShownDocument(selected, ref, model)
    val scope = rememberCoroutineScope()
    // The document is the last thing in the list, so everything else comes before its first entry.
    val scrollTo = { position: Int ->
        scope.launch { listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - (document.html?.size ?: 0) - 1 + position) }
        Unit
    }
    LazyColumn(Modifier.fillMaxSize(), listState) {
        top(repository, details.valueOrNull, model)
        if (upstream != null) item(key = "fork") { ForkStatusBar(repository, upstream, model) }
        item(key = "code") { CodeSection(repository, ref, model, canWrite) }
        item(key = "about") { AboutSection(repository, details.valueOrNull, model) }
        item(key = "documents") {
            Divider(Modifier.padding(top = 24.dp))
            DocumentTabs(documents, selected, onSelect = { selectedTitle = it.title }, document.html?.headings.orEmpty(), scrollTo)
        }
        document(document, repository, ref, canWrite, scrollTo)
        item(key = "end") { Spacer(Modifier.height(32.dp)) }
    }
}

private fun LazyListScope.top(repository: RepoOverviewQuery.Repository, details: RepoDetailsQuery.Repository?, model: RepoModel) {
    item(key = "notices") { RepoNotices(repository) }
    item(key = "header") { RepoHeading(repository, details) }
    item(key = "actions") { RepoActions(repository, model) }
}
