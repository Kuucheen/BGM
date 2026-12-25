package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.Conversation
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.PullTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.pulls.checks.ChecksTab
import io.github.kuucheen.bettergithub.feature.pulls.commits.CommitsTab
import io.github.kuucheen.bettergithub.feature.pulls.files.DiffVersion
import io.github.kuucheen.bettergithub.feature.pulls.files.FilesTab
import io.github.kuucheen.bettergithub.feature.pulls.files.rememberDiffListState
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import io.github.kuucheen.bettergithub.feature.pulls.merge.headline
import io.github.kuucheen.bettergithub.feature.pulls.merge.isFinished
import io.github.kuucheen.bettergithub.feature.pulls.review.FinishReviewSheet
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadContext

/** A pull request with its four tabs. */
@Composable
fun PullScreen(route: Route.Pull) {
    val navigator = LocalNavigator.current
    val models = rememberPullModels(route.repo, route.number)
    val state by models.pull.pull.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(route.tab) }
    val conversationList = rememberLazyListState()
    val pull = state.valueOrNull
    KeepInSync(route.repo, models)
    Column {
        // The title moves into the bar as soon as it has been scrolled away.
        val isScrolled by remember { derivedStateOf { conversationList.firstVisibleItemIndex > 0 } }
        val showsTitle = pull != null && (tab != PullTab.Conversation || isScrolled)
        TopBar(
            title = if (showsTitle) pull!!.title else "Pull request #${route.number}",
            subtitle = if (showsTitle) "${route.repo} #${route.number}" else "${route.repo}",
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.Pulls(route.repo)) },
            divider = false,
        ) { if (pull != null) PullBarActions(pull, models) }
        PullTabs(pull, models, tab) { tab = it }
        when (val current = state) {
            LoadState.Loading -> SkeletonList()
            is LoadState.Failed -> Box(Modifier.verticalScroll(rememberScrollState())) { ErrorState(current.error, models.pull::refresh) }
            is LoadState.Loaded -> PullContent(current.value, models, tab, { tab = it }, conversationList, route.commentId)
        }
    }
}

@Composable
private fun PullTabs(pull: PullDetail?, models: PullModels, selected: PullTab, onSelect: (PullTab) -> Unit) {
    val checks by models.checks.checks.state.collectAsStateWithLifecycle()
    val tabs = PullTab.entries.map { tab ->
        when (tab) {
            PullTab.Conversation -> NavTab("Conversation", Octicons.CommentDiscussion16)
            PullTab.Commits -> NavTab("Commits", Octicons.GitCommit16, pull?.commits)
            PullTab.Checks -> NavTab("Checks", Octicons.Checklist16, checks.valueOrNull?.size)
            PullTab.Files -> NavTab("Files changed", Octicons.FileDiff16, pull?.changedFiles)
        }
    }
    UnderlineNav(tabs, selected.ordinal, { onSelect(PullTab.entries[it]) })
}

@Composable
private fun PullContent(
    pull: PullDetail,
    models: PullModels,
    tab: PullTab,
    onTabChange: (PullTab) -> Unit,
    conversationList: LazyListState,
    linkedCommentId: Long?,
) {
    val threads by models.review.threads.state.collectAsStateWithLifecycle()
    val status by models.merge.status.state.collectAsStateWithLifecycle()
    val diff = rememberDiffListState()
    var openedThread by remember { mutableStateOf<ReviewThread?>(null) }
    var finishingReview by remember { mutableStateOf(false) }
    val reviews = threads.valueOrNull
    val context = rememberThreadContext(pull, models, hasPendingReview = reviews?.pendingReviewId != null)
    val finishReview = { finishingReview = true }
    val canWrite = status.valueOrNull?.permissions?.canMerge == true
    when (tab) {
        PullTab.Conversation -> ConversationTab(
            pull = pull,
            models = models,
            context = context,
            list = conversationList,
            linkedCommentId = linkedCommentId,
            onOpenTab = onTabChange,
            onOpenThread = {
                openedThread = it
                models.files.show(DiffVersion.All)
                onTabChange(PullTab.Files)
            },
            onFinishReview = finishReview,
        )
        PullTab.Commits -> Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            CommitsTab(pull.repo, models.commits) {
                models.files.show(DiffVersion.SingleCommit(it.oid, it.headline))
                onTabChange(PullTab.Files)
            }
        }
        PullTab.Checks -> ChecksTab(
            repo = pull.repo,
            model = models.checks,
            headSha = pull.head.sha,
            requiredChecks = status.valueOrNull?.takeIf { !it.state.isFinished }?.rules?.checks.orEmpty(),
            canWrite = canWrite,
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        )
        PullTab.Files -> FilesTab(
            pull,
            models,
            context,
            diff,
            openedThread,
            canComment = canWrite || !pull.metadata.isLocked,
            onThreadShown = { openedThread = null },
            onFinishReview = finishReview,
        )
    }
    if (finishingReview && reviews != null) FinishReviewSheet(reviews, context, pull.isAuthor, onDismiss = { finishingReview = false })
}

@Composable
private fun rememberThreadContext(pull: PullDetail, models: PullModels, hasPendingReview: Boolean): ThreadContext {
    val conversation = remember(pull.body.author, pull.metadata.participants) {
        Conversation(pull.repo, models.review.comments, pull.body.author.login, pull.metadata.participants.map { it.login })
    }
    return remember(pull.head, pull.canCommitSuggestions, conversation, hasPendingReview) {
        ThreadContext(pull.repo, models.review, conversation, pull.head, hasPendingReview, pull.canCommitSuggestions)
    }
}
