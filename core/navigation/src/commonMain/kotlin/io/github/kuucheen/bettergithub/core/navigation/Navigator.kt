package io.github.kuucheen.bettergithub.core.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Moves between screens. Get it with [LocalNavigator]; view models don't navigate. */
@Stable
interface Navigator {
    /** The root screen whose tab was tapped while it was already on screen. */
    val tabReselections: Flow<Route> get() = emptyFlow()

    fun navigate(route: Route)

    /** Swaps the current screen, for example after creating an issue or when switching repository tabs. */
    fun replace(route: Route)

    fun back()

    /** Ignore a repeated Back from a screen that is already leaving. */
    fun backFrom(route: Route) = back()

    /** Takes all pages of [repo] out of the history, the current one included, because the repository was deleted. */
    fun closeRepo(repo: RepoId)

    /** Opens links to GitHub inside the app when there is a screen for them, everything else in the browser. */
    fun openUrl(url: String)

    /** Opens [url] in the browser even if the app has a screen for it. */
    fun openInBrowser(url: String)

    /** Opens the share sheet. */
    fun share(url: String)

    /** The address of [route] on the current GitHub host, if it has one. */
    fun webUrl(route: Route): String?
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator provided") }
