package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.conversation.CommentCard
import io.github.kuucheen.bettergithub.core.conversation.Conversation
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeLabel
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectRow
import io.github.kuucheen.bettergithub.core.conversation.MetadataSection
import io.github.kuucheen.bettergithub.core.conversation.SubjectHeader
import io.github.kuucheen.bettergithub.core.conversation.TIMELINE_PADDING
import io.github.kuucheen.bettergithub.core.conversation.TimelineCard
import io.github.kuucheen.bettergithub.core.conversation.TimelineRow
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.issues.list.IssueFilter
import io.github.kuucheen.bettergithub.feature.issues.list.IssueQuery
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun IssueScreen(route: Route.Issue) {
    val model = koinViewModel<IssueModel> { parametersOf(IssueStart(route.repo, route.number, route.commentId)) }
    val navigator = LocalNavigator.current
    val state by model.issue.state.collectAsStateWithLifecycle()
    val isPullRequest by model.isPullRequest.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val issue = state.valueOrNull
    ShowMessages(model)
    LaunchedEffect(isPullRequest) {
        if (isPullRequest) navigator.replace(Route.Pull(route.repo, route.number, commentId = route.commentId))
    }
    Column {
        // The title moves into the bar as soon as it has been scrolled away.
        val showTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
        TopBar(
            title = if (issue != null && showTitle) issue.subject.title else "Issue #${route.number}",
            subtitle = if (issue != null && showTitle) "${route.repo} #${route.number}" else "${route.repo}",
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.Issues(route.repo)) },
        ) { if (issue != null) IssueBarActions(issue, model) }
        LoadContent(model.issue, Modifier.weight(1f)) { IssueConversation(it, model, listState) }
        if (issue != null) IssueComposer(issue, model)
    }
}

@Composable
private fun IssueConversation(issue: IssueDetails, model: IssueModel, listState: LazyListState) {
    val state by model.issue.state.collectAsStateWithLifecycle()
    val linkedEntry by model.linkedEntry.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val repo = issue.subject.repo
    val conversation = remember(issue.body.author.login, issue.metadata.participants) {
        Conversation(repo, model.comments, issue.body.author.login, issue.metadata.participants.map { it.login }, model.composer::quote)
    }
    val lines = remember(issue.timeline) { issue.timeline.lines() }
    // A stored version of the page is replaced by the current one, so the linked comment has to wait for that.
    val isFresh = (state as? LoadState.Loaded)?.refreshing == false
    LaunchedEffect(isFresh) { if (isFresh) model.showLinkedComment() }
    // Only once, so that people who come back from another screen find the page where they left it.
    var scrolledTo by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(linkedEntry) {
        val position = lines.indexOfFirst { it.key == linkedEntry }
        if (position < 0 || linkedEntry == scrolledTo) return@LaunchedEffect
        scrolledTo = linkedEntry
        listState.scrollToItem(ITEMS_ABOVE_TIMELINE + position)
    }
    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "header") { IssueHeader(issue) }
        item(key = "metadata") {
            MetadataSection(issue.metadata, model.metadata, issue.subject.title, Modifier.padding(horizontal = TIMELINE_PADDING))
        }
        item(key = "body") { TimelineCard { CommentCard(issue.body, conversation) } }
        item(key = "relations") { RelationsCards(issue, model) }
        items(lines, key = { it.key }) { line ->
            when (line) {
                is TimelineLine.Entry -> {
                    val highlight = if (line.key == linkedEntry) PrimerTheme.colors.background.attentionMuted else Color.Transparent
                    TimelineRow(line.entry, conversation, Modifier.background(highlight))
                }
                is TimelineLine.Gap -> GapRow(line, loading = "more-${line.cursor}" in running) { model.loadMore(line.cursor) }
            }
        }
    }
}

private const val ITEMS_ABOVE_TIMELINE = 4

@Composable
private fun IssueHeader(issue: IssueDetails) {
    val navigator = LocalNavigator.current
    val repo = issue.subject.repo
    Column {
        SubjectHeader(
            title = issue.subject.title,
            number = issue.subject.number,
            state = issue.subject.state,
            author = issue.body.author,
            createdAt = issue.body.createdAt,
            labels = issue.metadata.labels,
            onLabelClick = { navigator.navigate(Route.Issues(repo, "${IssueQuery.Default.with(IssueFilter.Label, listOf(it.name))}")) },
            badges = {
                issue.metadata.issueType?.let { type ->
                    IssueTypeLabel(type, onClick = {
                        navigator.navigate(Route.Issues(repo, "${IssueQuery.Default.with(IssueFilter.Type, listOf(type.name))}"))
                    })
                }
                if (issue.isPinned) IconText("Pinned", Octicons.Pin16)
                if (issue.metadata.isLocked) IconText("Locked", Octicons.Lock16)
            },
        )
        val origin = issue.relations.parent?.let { "Parent issue" to it.subject }
            ?: issue.relations.duplicateOf?.let { "Duplicate of" to it }
        if (origin != null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Text(origin.first, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
                LinkedSubjectRow(origin.second, repo)
            }
        }
    }
}

/** Stands for the events between the start and the end of a long timeline. */
@Composable
private fun GapRow(gap: TimelineLine.Gap, loading: Boolean, onLoad: () -> Unit) {
    val colors = PrimerTheme.colors
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(colors.background.muted)
            .border(1.dp, colors.border.muted)
            .padding(12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Text(plural(gap.hidden, "hidden item"), style = PrimerTheme.typography.bodySmall, color = colors.foreground.muted)
        Button("Load more", onLoad, loading = loading)
    }
}
