package io.github.kuucheen.bettergithub.feature.reposettings

import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Base class of the models behind settings pages, where every change is shown at once and sent in the background. */
abstract class SettingsModel : ScreenModel() {
    private val _done = MutableStateFlow(false)

    /** True once the thing this page is about was saved or deleted, see [CloseWhenDone]. */
    val done: StateFlow<Boolean> = _done.asStateFlow()

    protected fun close() {
        _done.value = true
    }

    /** Applies [new] to what is on screen, sends it with [request], and goes back to [old] if GitHub refuses. */
    protected fun <S, T> Loader<S>.change(key: String, old: T, new: T, apply: S.(T) -> S, request: suspend () -> Unit) {
        if (old == new || key in running.value) return
        val isRefreshing = (state.value as? LoadState.Loaded)?.refreshing == true
        update { it.apply(new) }
        action(key, onError = { update { it.apply(old) } }) {
            request()
            // What was already on its way doesn't know about the change yet.
            if (isRefreshing) refresh()
        }
    }
}

/** A form being filled in: [original] is what GitHub has, [draft] what the user made of it. */
data class Form<T>(val original: T, val draft: T) {
    val isChanged: Boolean get() = original != draft
}

/** The result of [load], or null when the repository doesn't have that setting or the user may not see it. */
internal suspend fun <T> optional(load: suspend () -> T): T? = try {
    load()
} catch (_: GitHubException.NotFound) {
    null
} catch (_: GitHubException.Forbidden) {
    null
} catch (_: GitHubException.Conflict) {
    null
} catch (_: GitHubException.Validation) {
    null
}

/** Everything a list endpoint has, for the lists that are shown as a whole. */
internal suspend fun <T> allPages(load: suspend (cursor: String?) -> Page<T>): List<T> {
    val items = mutableListOf<T>()
    var cursor: String? = null
    do {
        val page = load(cursor)
        items += page.items
        cursor = page.nextCursor
    } while (cursor != null)
    return items
}

/** Escapes a name for use as one segment of a REST path. */
internal val String.inPath: String get() = encodeURLPathPart()
