package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.pulls.checks.ChecksModel
import io.github.kuucheen.bettergithub.feature.pulls.commits.CommitsModel
import io.github.kuucheen.bettergithub.feature.pulls.files.FilesModel
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeModel
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewModel
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The view models of one pull request. All tabs share them, so that everything is only loaded once. */
@Stable
class PullModels(
    val pull: PullModel,
    val review: ReviewModel,
    val merge: MergeModel,
    val checks: ChecksModel,
    val commits: CommitsModel,
    val files: FilesModel,
) {
    /** Loads everything the conversation shows again. The other tabs have their own refresh. */
    fun refreshConversation() {
        pull.refresh()
        review.threads.refresh()
        merge.status.refresh()
        checks.checks.refresh()
    }

    /** Loads everything that belongs to the last commit again when [headSha] tells that there are new ones. */
    fun follow(headSha: String) {
        val before = pull.followedHead
        pull.followedHead = headSha
        if (before == null || before == headSha) return
        commits.commits.refresh()
        files.refreshLoaded()
        checks.checks.refresh()
        review.threads.refresh()
    }
}

@Composable
fun rememberPullModels(repo: RepoId, number: Int): PullModels {
    val parameters = { parametersOf(repo, number) }
    val pull = koinViewModel<PullModel>(parameters = parameters)
    val review = koinViewModel<ReviewModel>(parameters = parameters)
    val merge = koinViewModel<MergeModel>(parameters = parameters)
    val checks = koinViewModel<ChecksModel>(parameters = parameters)
    val commits = koinViewModel<CommitsModel>(parameters = parameters)
    val files = koinViewModel<FilesModel>(parameters = parameters)
    return remember(pull, review, merge, checks, commits, files) { PullModels(pull, review, merge, checks, commits, files) }
}

/** Tells the other view models what one of them changed, and asks again while GitHub is still working on something. */
@Composable
fun KeepInSync(repo: RepoId, models: PullModels) {
    val navigator = LocalNavigator.current
    val status by models.merge.status.state.collectAsStateWithLifecycle()
    val checks by models.checks.checks.state.collectAsStateWithLifecycle()
    val pull by models.pull.pull.state.collectAsStateWithLifecycle()
    ShowMessages(models.pull)
    ShowMessages(models.review)
    ShowMessages(models.merge)
    ShowMessages(models.checks)
    ShowMessages(models.commits)
    ShowMessages(models.files)
    LaunchedEffect(models) {
        launch {
            models.review.changes.collect {
                models.pull.refreshAfterChange()
                models.merge.status.refresh()
            }
        }
        launch { models.merge.changes.collect { models.pull.refreshAfterChange() } }
        launch { models.merge.reverted.collect { navigator.navigate(Route.Pull(repo, it)) } }
    }
    val shownHead = pull.valueOrNull?.head?.sha
    val currentHead = status.valueOrNull?.headSha
    LaunchedEffect(shownHead) { if (shownHead != null) models.follow(shownHead) }
    LaunchedEffect(currentHead) {
        if (currentHead != null && shownHead != null && currentHead != shownHead) models.pull.refreshAfterChange()
    }
    RepeatWhile(status.valueOrNull?.isUnsettled == true, every = 3.seconds, times = 10) { models.merge.status.refresh() }
    RepeatWhile(checks.valueOrNull.orEmpty().any { it.isRunning }, every = 30.seconds) {
        models.checks.checks.refresh()
        models.merge.status.refresh()
    }
}

/** Runs [block] again and again, but only while the screen is visible. */
@Composable
private fun RepeatWhile(condition: Boolean, every: Duration, times: Int = Int.MAX_VALUE, block: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(condition, lifecycle) {
        if (!condition) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            repeat(times) {
                delay(every)
                block()
            }
        }
    }
}
