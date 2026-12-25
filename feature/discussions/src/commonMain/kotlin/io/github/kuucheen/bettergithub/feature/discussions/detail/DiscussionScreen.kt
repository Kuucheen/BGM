package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.conversation.CommentCard
import io.github.kuucheen.bettergithub.core.conversation.Conversation
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun DiscussionScreen(route: Route.Discussion) {
    val model = koinViewModel<DiscussionModel> { parametersOf(route) }
    val navigator = LocalNavigator.current
    val state by model.discussion.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val discussion = state.valueOrNull
    ShowMessages(model)
    Column {
        // The title moves into the bar as soon as it has been scrolled away.
        val showTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
        TopBar(
            title = if (discussion != null && showTitle) discussion.title else "Discussion #${route.number}",
            subtitle = if (discussion != null && showTitle) "${route.repo} #${route.number}" else "${route.repo}",
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.Discussions(route.repo)) },
        ) { if (discussion != null) DiscussionBarActions(discussion, model) }
        when (val current = state) {
            LoadState.Loading -> SkeletonList(Modifier.weight(1f))
            is LoadState.Failed -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                ErrorState(current.error, model.discussion::refresh)
            }
            is LoadState.Loaded -> {
                val threads by model.threads.state.collectAsStateWithLifecycle()
                val people = remember(threads.items) {
                    threads.items.flatMap { listOf(it.top) + it.replies }.map { it.comment.author.login }.distinct()
                }
                Refreshable(current.refreshing || threads.refreshing, model::refresh, Modifier.weight(1f)) {
                    DiscussionConversation(current.value, people, model, listState)
                }
                DiscussionComposer(current.value, people, model)
            }
        }
    }
}

private val EDGE = 12.dp

/** Header, text, answer, order and the singled out comment. Each always has an item, so that positions are easy to calculate. */
private const val ITEMS_ABOVE_THREADS = 5
private const val SINGLED_OUT_POSITION = 4

@Composable
private fun DiscussionConversation(discussion: DiscussionDetails, people: List<String>, model: DiscussionModel, listState: LazyListState) {
    val navigator = LocalNavigator.current
    val threads by model.threads.state.collectAsStateWithLifecycle()
    val sort by model.sort.collectAsStateWithLifecycle()
    val singledOut by model.singledOut.collectAsStateWithLifecycle()
    val target by model.target.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val conversation = remember(discussion.body.author.login, people) {
        Conversation(discussion.repo, model.comments, discussion.body.author.login, people, model::quote)
    }
    val canReply = discussion.lockedText == null
    val actions = remember(canReply) {
        ThreadActions(
            onUpvote = { model.toggleUpvote(it.id, it.upvotes) },
            onSetAnswer = model::setAnswer,
            onReply = if (canReply) model::startReply else null,
            onLoadEarlier = model::loadEarlierReplies,
        )
    }
    val threadCard = @Composable { thread: ThreadUi, modifier: Modifier ->
        ThreadCard(thread, conversation, actions, target, isLoadingEarlier = "replies-${thread.id}" in running, modifier)
    }
    LaunchedEffect(Unit) { model.openLinkedComment() }
    LaunchedEffect(target) {
        val wanted = target?.takeIf { !it.isThreadReached }?.databaseId ?: return@LaunchedEffect
        target?.isThreadReached = true
        // Asks the model because what was collected for this composition can still be from before the comment was loaded.
        val position = model.threads.state.value.items.indexOfFirst { it.contains(wanted) }
        listState.scrollToItem(if (position >= 0) ITEMS_ABOVE_THREADS + position else SINGLED_OUT_POSITION)
    }
    LoadMoreEffect(listState, model.threads)
    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "header") {
            DiscussionHeader(discussion) { navigator.navigate(Route.Discussions(discussion.repo, discussion.category.slug)) }
        }
        item(key = "body") {
            CommentCard(discussion.body, conversation, Modifier.padding(horizontal = EDGE)) {
                DiscussionFooter(discussion, model, isVoting = DiscussionModel.VOTE in running)
            }
        }
        item(key = "answer") {
            discussion.answer?.let { answer ->
                val show = { answer.comment.databaseId?.let { model.showComment(it, "Answer") } ?: Unit }
                AnswerCard(answer, conversation, show, Modifier.padding(start = EDGE, end = EDGE, top = 12.dp))
            }
        }
        item(key = "sort") { CommentsHeader(discussion.commentCount, sort, model::sortBy) }
        item(key = "singled-out") {
            singledOut?.let { (thread, title) ->
                Column(Modifier.padding(start = EDGE, end = EDGE, bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
                    Text(title, style = PrimerTheme.typography.titleSmall, color = PrimerTheme.colors.foreground.muted)
                    threadCard(thread, Modifier)
                }
            }
        }
        pagedItems(threads, model.threads::retry, ThreadUi::id, dividers = false, empty = {}) { thread ->
            threadCard(thread, Modifier.padding(start = EDGE, end = EDGE, bottom = 12.dp))
        }
    }
}

@Composable
private fun DiscussionFooter(discussion: DiscussionDetails, model: DiscussionModel, isVoting: Boolean) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
        discussion.poll?.let { PollCard(it, isVoting, model::vote) }
        UpvoteButton(discussion.upvotes, { model.toggleUpvote(discussion.id, discussion.upvotes) })
    }
}

@Composable
private fun CommentsHeader(count: Int, sort: CommentSort, onSort: (CommentSort) -> Unit) {
    if (count == 0) return
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(plural(count, "comment"), Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
        if (count > 1) {
            val items = CommentSort.entries.map { MenuItem(it.title, selected = it == sort) { onSort(it) } }
            ActionMenu(items) { open ->
                Button(sort.title, open, variant = ButtonVariant.Invisible, trailingIcon = Octicons.TriangleDown16)
            }
        }
    }
}
