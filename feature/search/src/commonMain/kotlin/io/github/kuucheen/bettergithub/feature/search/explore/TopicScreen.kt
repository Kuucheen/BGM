package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.TopicTag
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.search.FilterChips
import io.github.kuucheen.bettergithub.feature.search.RepositoryRow
import io.github.kuucheen.bettergithub.feature.search.query.languageFilter
import io.github.kuucheen.bettergithub.feature.search.query.repositorySort
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val filters = listOf(repositorySort, languageFilter)

@Composable
fun TopicScreen(name: String, model: TopicModel = koinViewModel { parametersOf(name) }) {
    val navigator = LocalNavigator.current
    val topic by model.topic.state.collectAsStateWithLifecycle()
    val list by model.list.collectAsStateWithLifecycle()
    val repositories by list.repositories.state.collectAsStateWithLifecycle()
    val url = navigator.webUrl(Route.Topic(model.name)).orEmpty()
    val menu = listOf(
        MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) },
        MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
    )
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(topic.valueOrNull?.title ?: model.name, subtitle = "Topic", onBack = navigator::back) {
            ActionMenu(menu) { open -> KebabButton(open) }
        }
        PagedList(
            pager = list.repositories,
            key = RepositoryResult::id,
            // The same for all filters, so that choosing one doesn't scroll away from it.
            listState = rememberLazyListState(),
            contentPadding = PaddingValues(bottom = 16.dp),
            header = {
                // Always there, because the list would stay at the repositories if this was added above them later.
                item(key = "topic") { topic.valueOrNull?.let { TopicHeader(it, model) } ?: TopicPlaceholder() }
                item(key = "filters") {
                    Column(Modifier.padding(top = 12.dp)) {
                        repositories.totalCount?.let {
                            Text(
                                "${formatNumber(it)} public repositories",
                                Modifier.padding(horizontal = 16.dp),
                                style = PrimerTheme.typography.titleSmall,
                            )
                        }
                        FilterChips(filters, list.filters, model::show)
                        Divider()
                    }
                }
            },
            empty = {
                Blankslate(
                    title = "No repositories found",
                    description = "There are none about “${model.name}” with these filters.",
                    icon = Octicons.Repo24,
                )
            },
        ) { RepositoryRow(it, model) }
    }
}

@Composable
private fun TopicHeader(topic: TopicInfo, model: TopicModel) {
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp), Arrangement.spacedBy(16.dp)) {
        TopicTitle(topic)
        if (topic.page.body.isNotEmpty()) TopicDescription(topic, model)
        TopicActions(topic, model::toggleStar)
        if (topic.related.isNotEmpty()) RelatedTopics(topic.related)
        Divider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun TopicPlaceholder() {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 24.dp), Arrangement.spacedBy(16.dp)) {
        SkeletonText(width = 180.dp)
        SkeletonText(width = 320.dp)
        SkeletonText(width = 260.dp)
    }
}

@Composable
private fun TopicTitle(topic: TopicInfo) {
    val muted = PrimerTheme.colors.foreground.muted
    val facts = listOfNotNull(
        topic.page.fields["created_by"]?.let { "Created by $it" },
        topic.page.fields["released"]?.let { "Released $it" },
        topic.aliases.ifEmpty { null }?.let { "Also known as ${it.joinToString()}" },
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        topic.logoUrl?.let { AsyncImage(it, null, Modifier.size(64.dp), contentScale = ContentScale.Fit) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(topic.title, style = PrimerTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            facts.forEach {
                Text(it, style = PrimerTheme.typography.caption, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TopicDescription(topic: TopicInfo, model: TopicModel) {
    val description by model.description.state.collectAsStateWithLifecycle()
    val html = description.valueOrNull
    if (html == null) Text(topic.page.plainText) else GitHubHtml(html)
}

@Composable
private fun TopicActions(topic: TopicInfo, onStar: () -> Unit) {
    val navigator = LocalNavigator.current
    val links = listOf("url" to "Website", "github_url" to "GitHub", "wikipedia_url" to "Wikipedia")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (topic.id != null) {
            Button(
                if (topic.isStarred) "Starred" else "Star",
                onStar,
                size = ButtonSize.Small,
                leadingIcon = if (topic.isStarred) Octicons.StarFill16 else Octicons.Star16,
                count = topic.stars,
            )
        }
        links.forEach { (field, title) ->
            topic.page.fields[field]?.let { url -> Button(title, { navigator.openUrl(url) }, size = ButtonSize.Small) }
        }
    }
}

@Composable
private fun RelatedTopics(topics: List<String>) {
    val navigator = LocalNavigator.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Related topics", style = PrimerTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            topics.forEach { TopicTag(it, { navigator.navigate(Route.Topic(it)) }) }
        }
    }
}
