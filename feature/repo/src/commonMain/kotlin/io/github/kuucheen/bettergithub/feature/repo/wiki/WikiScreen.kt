package io.github.kuucheen.bettergithub.feature.repo.wiki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.ReadmePlace
import io.github.kuucheen.bettergithub.core.markup.ReadmePlaceholder
import io.github.kuucheen.bettergithub.core.markup.readme
import io.github.kuucheen.bettergithub.core.markup.rememberReadme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A rendered page with the parts all pages share. [pages] are the names of the pages these link to. */
data class WikiPage(val html: String, val sidebar: String?, val footer: String?, val pages: List<String>)

/**
 * There is no API for wikis, but their files can be read where GitHub serves raw content.
 * That works for pages written in Markdown in public repositories.
 */
class WikiModel(private val repo: RepoId, private val name: String, private val github: GitHubClient) : ScreenModel() {
    val page: Loader<WikiPage> = freshLoader {
        coroutineScope {
            val sidebar = async { renderOrNull("_Sidebar") }
            val footer = async { renderOrNull("_Footer") }
            val html = render(name)
            WikiPage(html, sidebar.await(), footer.await(), linkedPages(sidebar.await().orEmpty() + html, repo))
        }
    }

    private suspend fun render(name: String): String {
        val markdown = github.getText(rawWikiAddress(repo, name.encodeURLPathPart() + ".md"))
        return resolveWikiLinks(github.renderMarkdown(expandWikiLinks(markdown, repo), context = "$repo"), repo)
    }

    private suspend fun renderOrNull(name: String): String? = try {
        render(name)
    } catch (_: GitHubException.NotFound) {
        null
    }
}

@Composable
fun WikiScreen(repo: RepoId, page: String?) {
    val name = page?.decodeURLPart() ?: "Home"
    val model = koinViewModel<WikiModel>(key = "wiki:$repo/$name") { parametersOf(repo, name) }
    val navigator = LocalNavigator.current
    val state by model.page.state.collectAsStateWithLifecycle()
    val web = navigator.webUrl(Route.Wiki(repo, page)).orEmpty()
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    var choosing by remember { mutableStateOf(false) }
    val pages = state.valueOrNull?.pages.orEmpty()
    ShowMessages(model)
    RepoScaffold(
        repo = repo,
        tab = RepoTab.Wiki,
        menu = if (canWrite) wikiMenu(repo, page) else emptyList(),
        actions = { if (pages.isNotEmpty()) IconButton(Octicons.ListUnordered16, "Pages", { choosing = true }) },
    ) {
        when (val current = state) {
            LoadState.Loading -> WikiPlaceholder()
            is LoadState.Failed -> if (current.error is GitHubException.NotFound) UnreadableWiki(web) else ErrorState(
                current.error, model.page::refresh,
            )
            is LoadState.Loaded -> Refreshable(current.refreshing, model.page::refresh) { WikiContent(repo, name, current.value) }
        }
    }
    if (choosing) {
        PagesSheet(pages, name, onDismiss = { choosing = false }) {
            choosing = false
            navigator.navigate(Route.Wiki(repo, it))
        }
    }
}

@Composable
private fun wikiMenu(repo: RepoId, page: String?): List<MenuItem> {
    val navigator = LocalNavigator.current
    val home = navigator.webUrl(Route.Wiki(repo)).orEmpty()
    // The address of the wiki itself can't be edited, only that of its first page.
    val current = navigator.webUrl(Route.Wiki(repo, page ?: "Home")).orEmpty()
    return listOf(
        MenuItem("Edit page", Octicons.Pencil16, description = "Opens in the browser") { navigator.openInBrowser("$current/_edit") },
        MenuItem("New page", Octicons.Plus16, description = "Opens in the browser") { navigator.openInBrowser("$home/_new") },
        MenuItem("Page history", Octicons.History16, description = "Opens in the browser") { navigator.openInBrowser("$current/_history") },
    )
}

@Composable
private fun WikiContent(repo: RepoId, name: String, page: WikiPage) {
    val listState = rememberLazyListState()
    val document = rememberReadme(page.html, ReadmePlace(listState, entriesBefore = 1), repo)
    LazyColumn(Modifier.fillMaxSize(), listState) {
        item {
            Text(
                wikiPageTitle(name),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
                style = PrimerTheme.typography.titleLarge,
            )
            Divider(Modifier.padding(bottom = 16.dp))
        }
        if (document != null) readme(document) else item { ReadmePlaceholder() }
        item {
            page.sidebar?.let { sidebar ->
                BorderBox(
                    Modifier.padding(16.dp),
                ) { GitHubHtml(sidebar, Modifier.fillMaxWidth().padding(16.dp), repo = repo, compact = true) }
            }
            page.footer?.let { footer ->
                Divider()
                GitHubHtml(footer, Modifier.fillMaxWidth().padding(16.dp), repo = repo, compact = true)
            }
        }
    }
}

@Composable
private fun PagesSheet(pages: List<String>, current: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    BottomSheet(onDismiss, title = "Pages") {
        (listOf("Home") + pages).distinct().forEach { page ->
            val name = page.decodeURLPart()
            ActionListItem(wikiPageTitle(name), icon = Octicons.Book16, selected = name == current, onClick = { onSelect(page) })
        }
    }
}

@Composable
private fun UnreadableWiki(url: String) {
    val navigator = LocalNavigator.current
    Blankslate(
        "This page can't be shown here",
        description = "GitHub gives apps no access to wikis of private repositories, " +
            "to pages that aren't written in Markdown, and to wikis that are still empty.",
        icon = Octicons.Book24,
    ) { Button("Open in browser", { navigator.openInBrowser(url) }, leadingIcon = Octicons.LinkExternal16) }
}

@Composable
private fun WikiPlaceholder() {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(0.4f).height(26.dp))
        listOf(1f, 0.9f, 0.95f, 0.6f).forEach { SkeletonBox(Modifier.fillMaxWidth(it).height(14.dp)) }
    }
}
