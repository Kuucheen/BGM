package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Tells GitHub about a change the screen already shows. If that fails, [undo] takes it back and the error is shown. */
internal fun CoroutineScope.launchChange(showMessage: (String) -> Unit, undo: () -> Unit = {}, block: suspend () -> Unit): Job = launch {
    try {
        block()
    } catch (e: GitHubException) {
        undo()
        showMessage(e.message)
    }
}
