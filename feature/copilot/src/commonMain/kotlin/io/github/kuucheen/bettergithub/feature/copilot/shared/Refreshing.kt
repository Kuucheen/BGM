package io.github.kuucheen.bettergithub.feature.copilot.shared

import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager

/** Puts a newly loaded first page into a list without losing the later pages the user has already scrolled to. */
internal fun <T> mergeFirstPage(old: List<T>, fresh: Page<T>, key: (T) -> Any): List<T> =
    if (fresh.nextCursor == null) fresh.items else (fresh.items + old).distinctBy(key)

/** Updates the list in the background. A failure is ignored, because the next attempt follows soon. */
internal suspend fun <T : Any> Pager<T>.poll(key: (T) -> Any, loadFirstPage: suspend () -> Page<T>) {
    val fresh = quietly(loadFirstPage) ?: return
    update { mergeFirstPage(it, fresh, key) }
}

/** The result of [load], or null when it failed. For requests the user didn't ask for. */
internal suspend fun <T> quietly(load: suspend () -> T): T? = try {
    load()
} catch (_: GitHubException) {
    null
}
