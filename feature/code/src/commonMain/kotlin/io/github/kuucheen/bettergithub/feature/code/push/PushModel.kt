package io.github.kuucheen.bettergithub.feature.code.push

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import io.github.kuucheen.bettergithub.feature.code.shared.settled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PushModel(
    private val repo: RepoId,
    private val branch: String?,
    private val pusher: Pusher,
    private val changes: RepoChanges,
) : ScreenModel() {
    val target: Loader<PushTarget> = freshLoader { pusher.findTarget(repo, branch) }
    val suggestedBranch: Loader<String> = freshLoader { pusher.suggestBranch(repo, target.settled().first()) }

    private val _isPushing = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    /** Shown inside the sheet, which covers messages. */
    val error: StateFlow<String?> = _error.asStateFlow()

    val isPushing: StateFlow<Boolean> = _isPushing.asStateFlow()

    /** What happens after a commit. It is no parameter of [push], because the screen may be recreated in the meantime. */
    var onPushed: ((PushResult) -> Unit)? = null

    fun forgetError() {
        _error.value = null
    }

    fun push(edits: List<FileEdit>, message: CommitMessage, newBranch: String?, base: String?) {
        val target = target.state.value.valueOrNull ?: return
        if (_isPushing.value) return
        _error.value = null
        _isPushing.value = true
        viewModelScope.launch {
            try {
                val result = pusher.push(repo, target, edits, message, newBranch, base)
                changes.notify(repo)
                onPushed?.invoke(result)
            } catch (e: GitHubException) {
                _error.value = e.message
            } finally {
                // The branch may have moved, and the name of the new one is taken now, which the next attempt has to know.
                this@PushModel.target.refresh()
                suggestedBranch.refresh()
                _isPushing.value = false
            }
        }
    }
}
