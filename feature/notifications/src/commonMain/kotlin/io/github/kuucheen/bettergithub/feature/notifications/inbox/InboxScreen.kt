package io.github.kuucheen.bettergithub.feature.notifications.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberTabListState
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.SubjectDetails
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun InboxScreen(model: InboxModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val state by model.state.collectAsStateWithLifecycle()
    val selection by model.selection.collectAsStateWithLifecycle()
    val customFilters by model.customFilters.collectAsStateWithLifecycle()
    val undoable by model.undoable.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    ShowMessages(model)
    KeepUpToDate(model)
    LaunchedEffect(model, navigator) { model.destinations.collect(navigator::navigate) }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selection.isNotEmpty() || searching,
        onBackCompleted = { if (selection.isNotEmpty()) model.clearSelection() else searching = false },
    )

    Column(Modifier.fillMaxSize()) {
        if (selection.isEmpty()) {
            InboxTopBar(state, model, searching) {
                searching = !searching
                focusSearch = searching
            }
        } else {
            TopBar("${selection.size} selected", onBack = model::clearSelection, navigationIcon = Octicons.X24) {
                IconButton(Octicons.Tasklist24, "Select all", model::selectAll)
            }
        }
        UnderlineNav(
            InboxView.entries.map { it.tab(state.unreadCount) },
            state.filter.view.ordinal,
            // Reasons, repositories and types stay chosen when looking at another list.
            onSelect = { model.show(InboxView.entries[it], InboxQuery(state.filter.query.terms.filterNot { term -> term.qualifier == "is" && term.value in InboxQuery.views })) },
        )
        if (searching && selection.isEmpty()) {
            QueryInput(state.filter.query, model::setQuery, focus)
            if (focusSearch) LaunchedEffect(Unit) {
                focus.requestFocus()
                focusSearch = false
            }
        }
        InboxFilterBar(state, customFilters, model)
        Divider()
        Box(Modifier.weight(1f)) {
            ThreadList(state, selection, model)
            undoable?.let { UndoBar(it, model::undo, Modifier.align(Alignment.BottomCenter)) }
        }
        if (selection.isNotEmpty()) {
            val selected = state.threads.filter { it.id in selection }
            SelectionBar(
                view = state.filter.view,
                allSaved = state.savedIds.containsAll(selection),
                onAction = { model.perform(it, selected) },
                onSave = { model.toggleSaved(selected) },
            )
        }
    }
}

private fun InboxView.tab(unread: UnreadCount?) = when (this) {
    InboxView.Inbox -> if (unread?.isExact == false) NavTab("Inbox $unread", Octicons.Inbox16) else NavTab("Inbox", Octicons.Inbox16, unread?.value?.takeIf { it > 0 })
    InboxView.Saved -> NavTab(title, Octicons.Bookmark16)
    InboxView.Done -> NavTab(title, Octicons.Check16)
}

/** Looks for news while the screen is visible, and sends what the user did when they leave the app. */
@Composable
private fun KeepUpToDate(model: InboxModel) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(model, owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { model.poll() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.commit() }
}

@Composable
private fun InboxTopBar(state: InboxState, model: InboxModel, searching: Boolean, onSearch: () -> Unit) {
    val navigator = LocalNavigator.current
    var confirmsDone by remember { mutableStateOf(false) }
    val isInbox = state.filter.view == InboxView.Inbox
    val isFiltered = !state.filter.query.isEmpty
    TopBar("Notifications", divider = false) {
        if (searching) {
            IconButton(Octicons.X24, "Close search", onSearch)
        } else {
            val colors = PrimerTheme.colors.foreground
            IconButton(Octicons.Search24, "Search", onSearch, tint = if (isFiltered) colors.accent else colors.muted)
        }
        val items = listOfNotNull(
            MenuItem(
                if (isFiltered) "Mark these as read" else "Mark all as read",
                Octicons.Read16,
                enabled = state.threads.any { it.unread },
                onClick = { if (isFiltered) model.perform(TriageAction.Read, state.threads) else model.markEverythingRead() },
            ).takeIf { isInbox },
            MenuItem(
                if (isFiltered) "Mark these as done" else "Mark all as done",
                Octicons.Check16,
                enabled = state.threads.isNotEmpty(),
                onClick = { confirmsDone = true },
            ).takeIf { isInbox },
            MenuItem("Select all", Octicons.Tasklist16, enabled = state.threads.isNotEmpty(), onClick = model::selectAll),
            MenuItem("Notification settings", Octicons.Gear16, startsGroup = true, onClick = { navigator.navigate(Route.NotificationSettings) }),
            MenuItem("Open on github.com", Octicons.LinkExternal16, onClick = { navigator.webUrl(Route.Inbox)?.let(navigator::openInBrowser) }),
        )
        ActionMenu(items) { open -> KebabButton(open) }
    }
    if (confirmsDone) {
        val count = plural(state.threads.size, "notification")
        ConfirmDialog(
            title = "Mark $count as done?",
            text = if (state.endReached) "They move from the inbox to Done." else "These are the ones loaded so far. They move from the inbox to Done.",
            confirmText = "Mark as done",
            onConfirm = { model.perform(TriageAction.Done, state.threads) },
            onDismiss = { confirmsDone = false },
        )
    }
}

@Composable
private fun QueryInput(query: InboxQuery, onChange: (InboxQuery) -> Unit, focus: FocusRequester) {
    var text by rememberSaveable { mutableStateOf(query.toString()) }
    // The filters below the input change the query as well.
    LaunchedEffect(query) { if (InboxQuery.parse(text) != query) text = query.toString() }
    SearchInput(
        text,
        {
            text = it
            onChange(InboxQuery.parse(it))
        },
        Modifier.background(PrimerTheme.colors.component.headerBg)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .focusRequester(focus),
        placeholder = "Filter, such as repo:cli/cli reason:mention",
    )
}

@Composable
private fun ThreadList(state: InboxState, selection: Set<String>, model: InboxModel) {
    // Restoring the same filter after reading a thread should also restore the scroll position.
    val listState = key(state.filter) { rememberTabListState(Route.Inbox) }
    val details by model.details.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val offersAlerts by model.offersAlerts.collectAsStateWithLifecycle()
    LoadVisible(listState, state, model)
    Refreshable(state.refreshing, model::refresh) {
        LazyColumn(Modifier.fillMaxSize(), listState, PaddingValues(bottom = 80.dp)) {
            if (state.filter.view == InboxView.Saved && state.threads.isNotEmpty()) item(key = "note") { SavedNote() }
            if (offersAlerts && state.threads.isNotEmpty()) item(key = "offer") { AlertsOffer(model) }
            state.groups.forEach { group ->
                stickyHeader(key = "group:${group.title}") {
                    GroupHeader(group, onDone = { model.perform(TriageAction.Done, group.threads) }.takeIf { state.filter.view == InboxView.Inbox && selection.isEmpty() })
                }
                items(group.threads, key = { it.id }) { thread ->
                    ThreadItem(
                        thread = thread,
                        details = details[thread.id],
                        style = ThreadRowStyle(
                            showRepo = state.filter.grouping != Grouping.Repository,
                            isSaved = thread.id in state.savedIds && state.filter.view != InboxView.Saved,
                            isOpening = model.openKey(thread) in running,
                            selected = if (selection.isEmpty()) null else thread.id in selection,
                        ),
                        view = state.filter.view,
                        model = model,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            listEnd(state, model)
        }
    }
}

/** Loads more towards the end of the list, and details of what is on screen and a little below. */
@Composable
private fun LoadVisible(listState: LazyListState, state: InboxState, model: InboxModel) {
    val threads by rememberUpdatedState(state.threads)
    LaunchedEffect(listState, model) {
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
            Triple(visible.firstOrNull()?.index ?: 0, visible.lastOrNull()?.index ?: 0, threads)
        }.distinctUntilChanged().collectLatest { (first, last, threads) ->
            if (last >= listState.layoutInfo.totalItemsCount - 8) model.loadMore()
            // Not for everything that rushes by during a fling. Headers count as items too, so the range is a little generous.
            delay(120)
            model.loadDetails(threads.subList((first - 20).coerceIn(0, threads.size), (last + 8).coerceAtMost(threads.size).coerceAtLeast((first - 20).coerceIn(0, threads.size))))
        }
    }
}

@Composable
private fun ThreadItem(
    thread: NotificationThread,
    details: SubjectDetails?,
    style: ThreadRowStyle,
    view: InboxView,
    model: InboxModel,
    modifier: Modifier,
) {
    val done = SwipeAction("Done", Octicons.Check24, removesRow = true) { model.perform(TriageAction.Done, listOf(thread)) }
    val saves = !style.isSaved && view != InboxView.Saved
    val save = SwipeAction(if (saves) "Save" else "Unsave", if (saves) Octicons.Bookmark24 else Octicons.BookmarkSlash24, removesRow = view == InboxView.Saved) {
        model.toggleSaved(listOf(thread))
    }
    Swipeable(right = done.takeIf { view == InboxView.Inbox }, left = save, enabled = style.selected == null, modifier = modifier) {
        Column {
            ThreadRow(
                thread = thread,
                details = details,
                style = style,
                onClick = { if (style.selected == null) model.open(thread) else model.toggleSelected(thread.id) },
                onLongClick = { model.toggleSelected(thread.id) },
            )
            Divider()
        }
    }
}

@Composable
private fun GroupHeader(group: ThreadGroup, onDone: (() -> Unit)?) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    Column(Modifier.background(colors.background.muted)) {
        Row(
            Modifier.fillMaxWidth()
                .then(group.repo?.let { repo -> Modifier.clickable { navigator.navigate(Route.Repo(repo)) } } ?: Modifier)
                .heightIn(min = 40.dp).padding(start = 16.dp, end = 4.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            if (group.repo != null) Avatar(group.threads.first().repository.owner.avatarUrl, null, size = 20.dp, square = true)
            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(group.title, Modifier.weight(1f, fill = false), style = PrimerTheme.typography.button, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                CounterLabel(group.threads.size)
            }
            if (onDone != null) IconButton(Octicons.Check16, "Mark all of ${group.title} as done", onDone, iconSize = 16.dp)
        }
        Divider()
    }
}

@Composable
private fun SavedNote() {
    Text(
        "Saved on this device only. GitHub doesn't let apps see what you save on the website.",
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
    )
}

/** Asks for the permission to notify once the user has seen what they would be notified about. */
@Composable
private fun AlertsOffer(model: InboxModel) {
    Banner(
        "This app can look for new notifications in the background and show them on your device.",
        Modifier.padding(16.dp),
        title = "Know when somebody needs you",
        icon = Octicons.Bell16,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Turn on", model::acceptAlerts, variant = ButtonVariant.Primary, size = ButtonSize.Small)
            Button("Not now", model::declineAlerts, size = ButtonSize.Small)
        }
    }
}

private fun LazyListScope.listEnd(state: InboxState, model: InboxModel) {
    val error = state.error
    when {
        error != null -> item(key = "error") { ErrorState(error, model::retry) }
        state.isPaused -> item(key = "paused") {
            Column(Modifier.fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text("Looked through the latest ${plural(state.loaded.size, "notification")}", color = PrimerTheme.colors.foreground.muted)
                Button("Load older", model::loadOlder)
            }
        }
        state.threads.isEmpty() && state.loading -> item(key = "placeholder") { SkeletonList(avatar = false) }
        !state.endReached -> item(key = "more") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) } }
        state.threads.isEmpty() -> item(key = "empty") { EmptyInbox(state.filter, onClear = { model.setQuery(InboxQuery()) }) }
    }
}

@Composable
private fun EmptyInbox(filter: InboxFilter, onClear: () -> Unit) {
    when {
        !filter.query.isEmpty -> Blankslate("No notifications match", description = "${filter.query}", icon = Octicons.Filter24) {
            Button("Clear the filter", onClear)
        }
        filter.view == InboxView.Saved -> Blankslate(
            "Nothing saved",
            description = "Swipe a notification to the left to keep it here. GitHub has no API for saved notifications, so they stay on this device.",
            icon = Octicons.Bookmark24,
        )
        filter.view == InboxView.Done -> Blankslate("Nothing done yet", description = "Swipe a notification to the right when you are done with it.", icon = Octicons.Check24)
        else -> Blankslate("All caught up!", description = "Take a break, write some code, do what you do best.", icon = Octicons.Inbox24)
    }
}
