package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * The text somebody is writing. Every change is stored as a draft, which is only deleted after GitHub has accepted the text,
 * so nothing gets lost by leaving the screen, by errors or by the app being closed.
 *
 * Create it in the view model with [composerState], so that sending goes on when the user leaves the screen,
 * or with [rememberComposerState] for boxes that belong to a single item of a list.
 */
@Stable
class ComposerState internal constructor(
    private val key: String,
    private val drafts: DraftStore,
    private val scope: CoroutineScope,
    private val initialText: String = "",
) {
    var text: String by mutableStateOf(drafts.get(key).ifEmpty { initialText })
        private set

    var isExpanded: Boolean by mutableStateOf(false)
        private set

    /** Name of the button whose request is running, see [send]. */
    var sendingAction: String? by mutableStateOf(null)
        private set

    /** Why the last attempt to send failed. */
    var error: String? by mutableStateOf(null)
        private set

    val isSending: Boolean get() = sendingAction != null
    val isBlank: Boolean get() = text.isBlank()

    fun changeText(value: String) {
        text = value
        error = null
        if (value == initialText) drafts.clear(key) else drafts.set(key, value)
    }

    fun expand() {
        isExpanded = true
    }

    /** Closes the editor and keeps the text. */
    fun collapse() {
        isExpanded = false
    }

    /** Adds the comment as a quotation and opens the editor. */
    fun quote(comment: CommentUi) {
        append(quoted(comment.body))
    }

    /** Adds Markdown at the end and opens the editor. */
    fun append(markdown: String) {
        changeText(if (text.isBlank()) markdown else text.trimEnd() + "\n\n" + markdown)
        expand()
    }

    /** Forgets the text. */
    fun discard() {
        drafts.clear(key)
        text = initialText
        error = null
        isExpanded = false
    }

    /**
     * Runs [block] with the text and clears it afterwards. When [block] throws a `GitHubException`, the text stays and the
     * message is shown above the buttons. [action] tells several buttons apart: compare it with [sendingAction].
     * What has begun is finished even if the user leaves the screen.
     */
    fun send(action: String = SEND, block: suspend (text: String) -> Unit) {
        if (isSending) return
        sendingAction = action
        error = null
        scope.launch {
            try {
                val sent = text
                withContext(NonCancellable) { block(sent) }
                // Another comment may have been quoted meanwhile.
                if (text == sent) discard()
            } catch (e: GitHubException) {
                error = e.message
                expand()
            } finally {
                sendingAction = null
            }
        }
    }

    companion object {
        /** The [sendingAction] of the main button. */
        const val SEND = "send"
    }
}

/** Creates the state for the comment box of a screen. [key] identifies the draft, for example `cli/cli#12`. */
fun ScreenModel.composerState(drafts: DraftStore, key: String): ComposerState = ComposerState(key, drafts, viewModelScope)

/** A comment box that belongs to one item of a list, such as the reply box of a thread. [key] identifies the draft. */
@Composable
fun rememberComposerState(key: String): ComposerState {
    val drafts = koinInject<DraftStore>()
    val scope = rememberCoroutineScope()
    return remember(key) { ComposerState(key, drafts, scope) }
}

/** The text as a Markdown quotation, followed by an empty line for the answer. */
internal fun quoted(markdown: String): String =
    markdown.trim().lines().joinToString("\n") { if (it.isBlank()) ">" else "> $it" } + "\n\n"
