package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberTabListState
import io.github.kuucheen.bettergithub.feature.search.ConversationRow
import io.github.kuucheen.bettergithub.feature.search.RepositoryRow
import org.koin.compose.viewmodel.koinViewModel

private const val GOOD_FIRST_ISSUES = "is:open no:assignee label:\"good first issue\" sort:created-desc"

/** Things worth looking at for people who aren't searching for anything in particular. */
@Composable
fun ExploreScreen(model: ExploreModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val trending by model.trending.state.collectAsStateWithLifecycle()
    var collection by remember { mutableStateOf<RepositoryCollection?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        ExploreHeader()
        Refreshable((trending as? LoadState.Loaded)?.refreshing == true, model::refresh) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = rememberTabListState(Route.Explore),
                contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
            ) {
                item(key = "entrances") { Entrances(sectionPadding) }
                item(key = "trending") {
                    ListSection("New and popular this week", model.trending, moreText = "Trending", onMore = { navigator.navigate(Route.Trending) }) {
                        RepositoryRow(it, model)
                    }
                }
                item(key = "recommendations") { Recommendations(model) }
                item(key = "topics") { TopicSection(model.topics) }
                item(key = "releases") { ListSection("Released by projects you starred", model.releases, isPersonal = true) { ReleaseRow(it) } }
                item(key = "help") { ListSection("Your starred projects need help", model.helpWanted, isPersonal = true) { ConversationRow(it) } }
                item(key = "collections") { CollectionSection(model.collections, onOpen = { collection = it }) }
            }
        }
    }
    collection?.let { CollectionSheet(it, onDismiss = { collection = null }) }
}

/** Looks like the search field, but opens the search screen, which has the real one. */
@Composable
private fun ExploreHeader() {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.component.headerBg).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(44.dp)
                .clip(PrimerShape)
                .background(colors.background.default)
                .border(1.dp, colors.border.default, PrimerShape)
                .clickable(role = Role.Button) { navigator.navigate(Route.Search()) }
                .padding(horizontal = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Octicon(Octicons.Search16, null, tint = colors.foreground.muted)
            Text("Search GitHub", color = colors.foreground.muted)
        }
        Divider(color = colors.border.default)
    }
}

@Composable
private fun Entrances(modifier: Modifier) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    BorderBox(modifier) {
        NavigationRow("Trending repositories", Octicons.Flame16, { navigator.navigate(Route.Trending) }, iconColor = colors.severe)
        Divider()
        NavigationRow("Topics", Octicons.Hash16, { navigator.navigate(Route.Search("is:curated", SearchType.Topics)) }, iconColor = colors.accent)
        Divider()
        NavigationRow("Awesome lists", Octicons.ListUnordered16, { navigator.navigate(Route.Topic("awesome")) }, iconColor = colors.done)
        Divider()
        NavigationRow(
            "Good first issues", Octicons.Goal16,
            onClick = { navigator.navigate(Route.Search(GOOD_FIRST_ISSUES, SearchType.Issues)) }, iconColor = colors.success,
        )
    }
}

@Composable
private fun Recommendations(model: ExploreModel) {
    val topics by model.favoriteTopics.state.collectAsStateWithLifecycle()
    ListSection(
        title = "Recommended for you",
        loader = model.recommendations,
        description = topics.valueOrNull?.ifEmpty { null }?.let { "Because you starred repositories about ${it.joinToString()}" },
        isPersonal = true,
    ) { RepositoryRow(it, model) }
}
