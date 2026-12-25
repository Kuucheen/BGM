package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopicTag
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.search.results.TopicResult

internal val sectionPadding = Modifier.padding(horizontal = 16.dp)

/** A box with a few entries. Left out when there are none, and when [isPersonal], also when they can't be loaded. */
@Composable
internal fun <T> ListSection(
    title: String,
    loader: Loader<List<T>>,
    description: String? = null,
    moreText: String? = null,
    onMore: () -> Unit = {},
    isPersonal: Boolean = false,
    row: @Composable (T) -> Unit,
) {
    val state by loader.state.collectAsStateWithLifecycle()
    if (state.valueOrNull?.isEmpty() == true || (isPersonal && state is LoadState.Failed)) return
    Column(Modifier.padding(top = 16.dp)) {
        SectionHeader(title) { if (moreText != null) LinkText(moreText, onMore) }
        if (description != null) SectionDescription(description)
        BorderBox(sectionPadding) {
            LoadContent(loader, placeholder = { SkeletonList(rows = 3) }) { entries ->
                Column {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) Divider()
                        row(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionDescription(text: String) {
    Text(
        text,
        sectionPadding.padding(bottom = 12.dp),
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
    )
}

@Composable
internal fun ReleaseRow(release: StarredRelease) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = { navigator.navigate(Route.Release(release.repo, release.tag)) },
        leading = { Avatar(release.ownerAvatarUrl, null, size = 32.dp, square = true) },
    ) {
        Text("${release.repo}", style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconText(release.name, Octicons.Tag16, Modifier.weight(1f, fill = false))
            IconText(release.publishedAt.relativeTime(), icon = null)
        }
    }
}

@Composable
internal fun TopicSection(loader: Loader<List<TopicResult>>) {
    val navigator = LocalNavigator.current
    val state by loader.state.collectAsStateWithLifecycle()
    val topics = state.valueOrNull.orEmpty()
    if (topics.isEmpty()) return
    Column(Modifier.padding(top = 16.dp)) {
        SectionHeader("Popular topics") { LinkText("All topics", { navigator.navigate(Route.Search("is:curated", SearchType.Topics)) }) }
        FlowRow(sectionPadding, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(10.dp)) {
            topics.forEach { topic -> TopicTag(topic.title, { navigator.navigate(Route.Topic(topic.name)) }) }
        }
    }
}

@Composable
internal fun CollectionSection(loader: Loader<List<RepositoryCollection>>, onOpen: (RepositoryCollection) -> Unit) {
    val state by loader.state.collectAsStateWithLifecycle()
    val collections = state.valueOrNull.orEmpty()
    if (collections.isEmpty()) return
    Column(Modifier.padding(top = 16.dp)) {
        SectionHeader("Collections", count = collections.size)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(collections, key = { it.name }) { CollectionCard(it) { onOpen(it) } }
        }
    }
}

@Composable
private fun CollectionCard(collection: RepositoryCollection, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Column(
        Modifier
            .width(260.dp)
            .height(148.dp)
            .clip(PrimerShape)
            .background(colors.background.default)
            .border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(collection.title, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            collection.description,
            Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp),
            style = PrimerTheme.typography.bodySmall,
            color = colors.foreground.muted,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        IconText(plural(collection.repositories.size + collection.links.size, "project"), Octicons.Stack16)
    }
}
