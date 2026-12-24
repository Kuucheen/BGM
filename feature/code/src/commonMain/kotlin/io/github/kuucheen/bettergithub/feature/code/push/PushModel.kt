package io.github.kuucheen.bettergithub.feature.code.push

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

class PushModel(
    private val repo: RepoId,
    private val branch: String?,
    private val pusher: Pusher,
    private val changes: RepoChanges,
) : ScreenModel() {
    val target: Loader<PushTarget> = freshLoader { pusher.findTarget(repo, branch) }
    val suggestedBranch: Loader<String> = freshLoader { pusher.suggestBranch(repo, target.state.mapNotNull { it.valueOrNull }.first()) }

    private val _isPushing = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    /** Shown inside the sheet, which covers messages. */
    val error: StateFlow<String?> = _error.asStateFlow()

    val isPushing: StateFlow<Boolean> = _isPushing.asStateFlow()

    fun push(edits: List<FileEdit>, message: CommitMessage, newBranch: String?, base: String?, onDone: (PushResult) -> Unit) {
        val target = target.state.value.valueOrNull ?: return
        _error.value = null
        viewModelScope.launch {
            _isPushing.value = true
            try {
                val result = pusher.push(repo, target, edits, message, newBranch, base)
                changes.notify(repo)
                onDone(result)
            } catch (e: GitHubException) {
                _error.value = e.message
                // The branch may have moved, which the next attempt has to know.
                this@PushModel.target.refresh()
            } finally {
                _isPushing.value = false
            }
        }
    }
}
