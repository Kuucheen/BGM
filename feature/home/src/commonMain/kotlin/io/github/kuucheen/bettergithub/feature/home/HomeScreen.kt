package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberTabListState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private enum class HomeSheet { Customize, Favorites, ActivityFilter }

/** How much of the feed is shown while other sections follow it. */
private const val ACTIVITY_PREVIEW = 5

private val sectionPadding = Modifier.padding(horizontal = 16.dp)

@Composable
fun HomeScreen(
    model: HomeModel = koinViewModel(),
    activity: ActivityModel = koinViewModel(),
    settings: HomeSettings = koinInject(),
    accounts: AccountManager = koinInject(),
) {
    val sections = settings.sections.arrangement(HomeSection.entries).visible
    val workItems = settings.workItems.arrangement(WorkItem.entries).visible
    val attention by model.attention.state.collectAsStateWithLifecycle()
    val counts by model.workCounts.collectAsStateWithLifecycle()
    val recents by model.recentRepositories.collectAsStateWithLifecycle()
    val feed by activity.state.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<HomeSheet?>(null) }
    var feedExpanded by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    ShowMessages(activity)
    LifecycleResumeEffect(model) {
        model.refreshIfStale()
        onPauseOrDispose { }
    }

    // Sections without any content are left out instead of explaining themselves.
    val shown = sections.filter { (it != HomeSection.Recent || recents.isNotEmpty()) && (it != HomeSection.Work || workItems.isNotEmpty()) }
    Column(Modifier.fillMaxSize()) {
        HomeHeader(accounts)
        Refreshable(
            refreshing = feed.refreshing || (attention as? LoadState.Loaded)?.refreshing == true,
            onRefresh = {
                model.refresh()
                activity.refresh()
            },
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = rememberTabListState(Route.Home),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                shown.forEach { section ->
                    item(key = section.name) {
                        HomeSectionHeader(section, isFirst = section == shown.first(), onOpen = { sheet = it })
                        when (section) {
                            HomeSection.Attention -> AttentionBox(attention, model.attention::refresh, sectionPadding)
                            HomeSection.Work -> WorkGrid(workItems, counts, model.login, sectionPadding)
                            HomeSection.Favorites -> FavoritesBox(model, { sheet = HomeSheet.Favorites }, sectionPadding)
                            HomeSection.Recent -> RecentBox(model, sectionPadding)
                            HomeSection.Activity -> Unit
                        }
                    }
                    if (section == HomeSection.Activity) {
                        activityFeed(feed, activity, preview = section != shown.last(), feedExpanded) { feedExpanded = !feedExpanded }
                    }
                }
                if (shown.isEmpty()) item { NothingToShow { sheet = HomeSheet.Customize } }
            }
        }
    }
    when (sheet) {
        HomeSheet.Customize -> CustomizeSheet(settings) { sheet = null }
        HomeSheet.Favorites -> FavoritesSheet(model, { sheet = null })
        HomeSheet.ActivityFilter -> {
            val hidden by activity.hiddenKinds.collectAsStateWithLifecycle()
            ActivityFilterSheet(hidden, activity::setHidden) { sheet = null }
        }
        null -> Unit
    }
}

/** The first section also has the button that leads to choosing the sections. */
@Composable
private fun HomeSectionHeader(section: HomeSection, isFirst: Boolean, onOpen: (HomeSheet) -> Unit) {
    SectionHeader(section.title) {
        // The icons are smaller than their buttons. This aligns them with the edge of the boxes below.
        Row(Modifier.offset(x = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            when (section) {
                HomeSection.Favorites -> IconButton(Octicons.Pencil16, "Edit favorites", { onOpen(HomeSheet.Favorites) }, iconSize = 16.dp)
                HomeSection.Activity -> IconButton(Octicons.Filter16, "Filter activity", { onOpen(HomeSheet.ActivityFilter) }, iconSize = 16.dp)
                else -> Unit
            }
            if (isFirst) IconButton(Octicons.Sliders16, "Customize home", { onOpen(HomeSheet.Customize) }, iconSize = 16.dp)
        }
    }
}

@Composable
private fun NothingToShow(onCustomize: () -> Unit) {
    Blankslate("Nothing to show", description = "You have hidden everything on this page.", icon = Octicons.Home24) {
        Button("Customize home", onCustomize, leadingIcon = Octicons.Sliders16)
    }
}

/** With [preview] only the beginning is shown until the user asks for more, so that the sections below stay reachable. */
private fun LazyListScope.activityFeed(state: ActivityState, model: ActivityModel, preview: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val visible = if (preview && !expanded) state.items.take(ACTIVITY_PREVIEW) else state.items
    items(visible, key = { it.id }) { ActivityCard(it, model, sectionPadding.padding(bottom = 12.dp)) }
    val error = state.error
    when {
        error != null -> item(key = "activity-error") { ErrorState(error, model::retry) }
        state.loading -> item(key = "activity-loading") { SkeletonList(rows = 4) }
        state.items.isEmpty() && state.endReached -> item(key = "activity-empty") { EmptyFeed() }
        preview -> if (state.items.size > ACTIVITY_PREVIEW) {
            item(key = "activity-more") { ShowMoreRow(if (expanded) "Show less" else "Show more activity", expanded, onToggle) }
        }
        state.endReached -> item(key = "activity-end") {
            Text(
                "That's everything from the last 30 days",
                Modifier.fillMaxWidth().padding(16.dp),
                textAlign = TextAlign.Center,
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
    val needsMore = !state.loading && error == null && !state.endReached && (!preview || state.items.size < ACTIVITY_PREVIEW)
    if (needsMore) {
        item(key = "activity-next") {
            LaunchedEffect(state) { model.loadMore() }
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { Spinner(size = 24.dp) }
        }
    }
}

@Composable
private fun EmptyFeed() {
    val navigator = LocalNavigator.current
    Blankslate("No activity yet", description = "Follow people and watch repositories to see here what they are up to.", icon = Octicons.Broadcast24) {
        Button("Explore GitHub", { navigator.navigate(Route.Explore) }, leadingIcon = Octicons.Telescope16)
    }
}
