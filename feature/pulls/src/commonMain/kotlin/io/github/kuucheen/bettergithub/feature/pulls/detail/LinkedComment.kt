package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.network.graphql.type.Comment
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import io.github.kuucheen.bettergithub.feature.pulls.review.isOnlyReplies

/** Whether this entry shows the comment with the number [commentId], which is part of links like `#issuecomment-123`. */
fun TimelineEntry.shows(commentId: Long, threads: List<ReviewThread>): Boolean = when (this) {
    is TimelineEntry.Comment -> comment.databaseId == commentId
    is TimelineEntry.Review -> comment.databaseId == commentId ||
        threads.any { thread -> thread.reviewId == id && thread.comments.any { it.comment.databaseId == commentId } }
    is TimelineEntry.CommitThread -> comments.any { it.databaseId == commentId }
    else -> false
}

/** Reviews that only answer in older threads are shown there. While the [threads] are loading nobody knows which ones do. */
fun List<TimelineEntry>.withoutRepeatedReviews(threads: List<ReviewThread>?): List<TimelineEntry> =
    if (threads == null) this else filterNot { it is TimelineEntry.Review && it.isOnlyReplies(threads) }

/** Loads the timeline until the linked comment is there, and returns the id of its entry. */
@Composable
internal fun rememberLinkedEntry(commentId: Long?, models: PullModels): String? {
    var entryId by rememberSaveable { mutableStateOf<String?>(null) }
    val reviews by models.review.threads.state.collectAsStateWithLifecycle()
    val hasThreads = reviews !is LoadState.Loading
    LaunchedEffect(commentId, hasThreads) {
        if (commentId == null || !hasThreads || entryId != null) return@LaunchedEffect
        val threads = reviews.valueOrNull?.threads.orEmpty()
        models.pull.loadUntil { it.shows(commentId, threads) }
        entryId = models.pull.timeline.state.value.items.firstOrNull { it.shows(commentId, threads) }?.id
    }
    return entryId
}
