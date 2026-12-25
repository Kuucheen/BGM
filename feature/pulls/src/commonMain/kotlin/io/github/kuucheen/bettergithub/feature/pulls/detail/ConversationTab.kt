package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.CommentCard
import io.github.kuucheen.bettergithub.core.conversation.CommentComposer
import io.github.kuucheen.bettergithub.core.conversation.MetadataSection
import io.github.kuucheen.bettergithub.core.conversation.TIMELINE_PADDING
import io.github.kuucheen.bettergithub.core.conversation.TimelineCard
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.conversation.TimelineRow
import io.github.kuucheen.bettergithub.core.conversation.grouped
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.PullTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeBoxView
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeSummaryRow
import io.github.kuucheen.bettergithub.feature.pulls.merge.isFinished
import io.github.kuucheen.bettergithub.feature.pulls.review.PendingReviewBar
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadCard
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val CLOSE = "close"

/** Description, timeline and merge box, with the comment box at the bottom. */
@Composable
internal fun ConversationTab(
    pull: PullDetail,
    models: PullModels,
    context: ThreadContext,
    list: LazyListState,
    linkedCommentId: Long?,
    onOpenTab: (PullTab) -> Unit,
    onOpenThread: (ReviewThread) -> Unit,
    onFinishReview: () -> Unit,
) {
    val state by models.pull.pull.state.collectAsStateWithLifecycle()
    val reviews by models.review.threads.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Column {
        Refreshable((state as? LoadState.Loaded)?.refreshing == true, models::refreshConversation, Modifier.weight(1f)) {
            ConversationList(pull, models, context, list, linkedCommentId, onOpenTab, onOpenThread)
        }
        reviews.valueOrNull?.takeIf { it.pendingReviewId != null }?.let { PendingReviewBar(it.pendingComments, onFinishReview) }
        PullComposer(pull, models, onSent = { scope.launch { list.scrollToEnd() } })
    }
}

@Composable
private fun ConversationList(
    pull: PullDetail,
    models: PullModels,
    context: ThreadContext,
    list: LazyListState,
    linkedCommentId: Long?,
    onOpenTab: (PullTab) -> Unit,
    onOpenThread: (ReviewThread) -> Unit,
) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val timeline by models.pull.timeline.state.collectAsStateWithLifecycle()
    val reviews by models.review.threads.state.collectAsStateWithLifecycle()
    val threads = reviews.valueOrNull?.threads
    val entries = remember(timeline.items, threads) { timeline.items.withoutRepeatedReviews(threads).grouped() }
    val threadsByReview = remember(threads) { threads.orEmpty().groupBy { it.reviewId } }
    val conversation = remember(context.conversation) {
        context.conversation.copy(comments = models.pull.comments, onQuote = models.pull.composer::quote)
    }
    val linkedEntry = rememberLinkedEntry(linkedCommentId, models)
    LoadMoreEffect(list, models.pull.timeline)
    // Only once, so that people who come back from another tab or screen find the page where they left it.
    LaunchedEffect(linkedEntry) {
        val position = entries.indexOfFirst { it.id == linkedEntry }
        if (position < 0 || models.pull.scrolledTo == linkedEntry) return@LaunchedEffect
        models.pull.scrolledTo = linkedEntry
        list.scrollToItem(ITEMS_ABOVE_TIMELINE + position)
    }
    val showMergeBox: () -> Unit = {
        scope.launch { list.scrollToEnd() }
    }
    val inset = Modifier.padding(horizontal = TIMELINE_PADDING)
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "header") {
            PullHeader(
                pull = pull,
                onLabelClick = { navigator.navigate(Route.Pulls(pull.repo, "is:open label:\"${it.name}\"")) },
                onOpenFiles = { onOpenTab(PullTab.Files) },
            )
        }
        item(key = "overview") {
            Column(inset, Arrangement.spacedBy(8.dp)) {
                if (!pull.state.isFinished) MergeSummaryRow(models, onClick = showMergeBox)
                if (pull.stack.size > 1) StackSection(pull)
                MetadataSection(pull.metadata, models.pull.metadata, pull.title)
            }
        }
        item(key = "body") { TimelineCard { CommentCard(pull.body, conversation) } }
        items(entries, key = { it.id }, contentType = { it::class }) { entry ->
            val highlight = if (entry.id == linkedEntry) PrimerTheme.colors.background.attentionMuted else Color.Transparent
            TimelineRow(entry, conversation, Modifier.background(highlight), reviewContent = { review ->
                ReviewDetails(review, threadsByReview[review.id].orEmpty(), context, models, onOpenThread)
            })
        }
        val error = timeline.error
        when {
            error != null -> item(key = "error") { LoadError(error.message, models.pull.timeline::retry) }
            !timeline.endReached -> item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) }
            }
        }
        (reviews as? LoadState.Failed)?.let { failed ->
            item(key = "threads-error") {
                LoadError("Review comments couldn't be loaded. ${failed.error.message}", models.review.threads::refresh)
            }
        }
        item(key = "merge") { MergeBoxView(pull, models, onOpenChecks = { onOpenTab(PullTab.Checks) }, inset.padding(top = 8.dp)) }
    }
}

/** Goes to the merge box and the newest comments. Comments only get their full height after they have been shown. */
private suspend fun LazyListState.scrollToEnd() {
    withTimeoutOrNull(1.seconds) {
        while (true) {
            if (canScrollForward) scrollToItem(layoutInfo.totalItemsCount - 1)
            withFrameNanos {}
        }
    }
}

/** Header, overview and description. */
private const val ITEMS_ABOVE_TIMELINE = 3

@Composable
private fun LoadError(message: String, onRetry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), color = PrimerTheme.colors.foreground.muted)
        Button("Try again", onRetry)
    }
}

/** The threads a review started, and a button for withdrawing its effect. */
@Composable
private fun ReviewDetails(
    review: TimelineEntry.Review,
    threads: List<ReviewThread>,
    context: ThreadContext,
    models: PullModels,
    onOpenThread: (ReviewThread) -> Unit,
) {
    val status by models.merge.status.state.collectAsStateWithLifecycle()
    val merge = status.valueOrNull
    var dismissing by rememberSaveable { mutableStateOf(false) }
    threads.forEach { thread ->
        val openDiff = if (thread.range != null || thread.isOnFile) ({ onOpenThread(thread) }) else null
        ThreadCard(thread, context, Modifier.padding(vertical = 6.dp), showExcerpt = true, onOpenDiff = openDiff)
    }
    val canDismiss = merge != null && !merge.state.isFinished && merge.permissions.canMerge
    if (canDismiss && review.state == PullRequestReviewState.CHANGES_REQUESTED) {
        Button("Dismiss review", { dismissing = true }, Modifier.padding(start = 44.dp, bottom = 8.dp), size = ButtonSize.Small)
    }
    if (dismissing) DismissReviewDialog({ models.review.dismiss(review.id, it) }, onDismiss = { dismissing = false })
}

@Composable
private fun DismissReviewDialog(onConfirm: (message: String) -> Unit, onDismiss: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    PrimerDialog(
        title = "Dismiss review",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Dismiss review",
                {
                    onConfirm(reason.trim())
                    onDismiss()
                },
                variant = ButtonVariant.Danger,
                enabled = reason.isNotBlank(),
            )
        },
    ) {
        FormField("Why are you dismissing this review?", required = true) { TextInput(reason, { reason = it }, minLines = 2) }
    }
}

@Composable
private fun PullComposer(pull: PullDetail, models: PullModels, onSent: () -> Unit) {
    val state by models.merge.status.state.collectAsStateWithLifecycle()
    val status = state.valueOrNull
    CommentComposer(
        state = models.pull.composer,
        onSend = {
            models.pull.comment(it)
            onSent()
        },
        repo = pull.repo,
        mentions = pull.metadata.participants.map { it.login },
        lockedText = "This conversation has been locked and limited to collaborators."
            .takeIf { pull.metadata.isLocked && status?.permissions?.canMerge != true },
    ) { composer ->
        val change = when {
            status == null -> null
            status.permissions.canClose -> "Close" to { models.merge.close(status) }
            status.permissions.canReopen -> "Reopen" to { models.merge.reopen(status) }
            else -> null
        }
        if (change != null) {
            Button(
                text = if (composer.isBlank) "${change.first} pull request" else "${change.first} with comment",
                onClick = {
                    composer.send(CLOSE) { text ->
                        if (text.isNotBlank()) models.pull.comment(text)
                        change.second()
                    }
                },
                variant = if (change.first == "Close") ButtonVariant.Danger else ButtonVariant.Default,
                enabled = !composer.isSending,
                loading = composer.sendingAction == CLOSE,
            )
        }
    }
}
