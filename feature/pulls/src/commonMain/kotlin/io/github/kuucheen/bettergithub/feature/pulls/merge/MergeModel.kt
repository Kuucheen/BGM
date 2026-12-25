package io.github.kuucheen.bettergithub.feature.pulls.merge

import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.conversation.pullSubjectState
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestBranchUpdateMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullMergeStatusQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.fold

/** The state of the merge box and everything its buttons do. */
class MergeModel(private val repo: RepoId, private val number: Int, private val github: GitHubClient) : ScreenModel() {
    private val merging = MergeRequests(repo, number, github)

    val status: Loader<MergeStatus> = freshLoader { load() }

    /** What was entered for a merge that failed, so that nobody has to write the commit message again. */
    internal var failedMerge: MergeChoice? = null
        private set

    /** Title and text for a revert that failed. */
    internal var failedRevert: CommitText? = null
        private set

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits after every change, because the header and the timeline show it too. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    private val _reverted = MutableSharedFlow<Int>(extraBufferCapacity = 1)

    /** The number of the pull request that reverts this one, right after creating it. */
    val reverted: SharedFlow<Int> = _reverted.asSharedFlow()

    private suspend fun load(): MergeStatus = coroutineScope {
        val query = async { github.query(PullMergeStatusQuery(repo.owner, repo.name, number)) }
        val repository = query.await().repository ?: throw GitHubException.NotFound()
        val pull = repository.pullRequest ?: throw GitHubException.NotFound()
        val isOpen = !pullSubjectState(pull.state, pull.isDraft).isFinished
        repository.toMergeStatus(if (isOpen) loadRulesets(pull.baseRefName) else BranchRules())
    }

    /** Rulesets only refine the explanation, so a failure here must not hide the merge box. */
    private suspend fun loadRulesets(branch: String): BranchRules = try {
        github.get<List<RuleResponse>>("/repos/$repo/rules/branches/${branch.encodePath()}", "per_page" to 100)
            .fold(BranchRules()) { rules, rule -> rules + rule.toRules() }
    } catch (_: GitHubException) {
        BranchRules()
    }

    fun merge(status: MergeStatus, choice: MergeChoice, bypassRules: Boolean) = change("merge") {
        failedMerge = choice
        merging.merge(status, choice, bypassRules)
        failedMerge = null
        update { it.copy(state = SubjectState.PullMerged) }
    }

    fun enableAutoMerge(status: MergeStatus, choice: MergeChoice) = change("merge") {
        failedMerge = choice
        merging.enableAutoMerge(status, choice)
        failedMerge = null
        update { it.copy(autoMerge = AutoMerge(choice.method, enabledBy = null)) }
    }

    fun disableAutoMerge(status: MergeStatus) = change("merge") {
        merging.disableAutoMerge(status.pullId)
        update { it.copy(autoMerge = null) }
    }

    /** Enters the queue now, or as soon as the requirements are met. */
    fun mergeWhenReady(status: MergeStatus, jump: Boolean = false) = change("merge") {
        if (status.permissions.canEnableAutoMerge && !jump) {
            val method = status.queue?.method ?: status.methods.firstOrNull() ?: PullRequestMergeMethod.MERGE
            merging.enableAutoMerge(status, MergeChoice(method, text = null, email = null))
        } else {
            merging.enqueue(status, jump)
        }
    }

    fun leaveQueue(status: MergeStatus) = change("merge") { merging.dequeue(status.pullId) }

    fun updateBranch(status: MergeStatus, method: PullRequestBranchUpdateMethod) = change("update") {
        merging.updateBranch(status, method)
        showMessage("The branch is being updated")
    }

    fun setDraft(status: MergeStatus, draft: Boolean) = change("draft") {
        merging.setDraft(status.pullId, draft)
        update { it.copy(state = if (draft) SubjectState.PullDraft else SubjectState.PullOpen) }
    }

    fun close(status: MergeStatus) = change("close") {
        merging.close(status.pullId)
        update { it.copy(state = SubjectState.PullClosed) }
    }

    fun reopen(status: MergeStatus) = change("close") {
        merging.reopen(status.pullId)
        update { it.copy(state = SubjectState.PullOpen) }
    }

    fun deleteBranch(status: MergeStatus) = change("branch") {
        val refId = status.head.refId ?: return@change
        merging.deleteBranch(refId)
        update { it.copy(head = it.head.copy(refId = null)) }
    }

    fun restoreBranch(status: MergeStatus) = change("branch") { merging.restoreBranch(status) }

    fun revert(status: MergeStatus, title: String, body: String, draft: Boolean) = action("revert") {
        failedRevert = CommitText(title, body)
        _reverted.emit(merging.revert(status.pullId, title, body, draft))
        failedRevert = null
    }

    private fun update(change: (MergeStatus) -> MergeStatus) = status.update(change)

    /** Runs a change and then asks GitHub what the pull request looks like now. */
    private fun change(key: String, block: suspend () -> Unit) = action(key) {
        block()
        _changes.emit(Unit)
        status.refresh()
    }
}
