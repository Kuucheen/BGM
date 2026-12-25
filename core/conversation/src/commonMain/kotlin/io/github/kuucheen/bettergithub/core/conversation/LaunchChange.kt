package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tells GitHub about a change the screen already shows, even if the user leaves the screen meanwhile. If that fails, [undo]
 * takes it back and the error is shown.
 */
internal fun CoroutineScope.launchChange(showMessage: (String) -> Unit, undo: () -> Unit = {}, block: suspend () -> Unit): Job = launch {
    try {
        withContext(NonCancellable) { block() }
    } catch (e: GitHubException) {
        undo()
        showMessage(e.message)
    }
}
