package io.github.kuucheen.bettergithub.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Implemented by each platform. */
interface PlatformActions {
    fun openInBrowser(url: String)
    fun share(url: String)
}

enum class AppTab(val title: String, val icon: ImageVector, val selectedIcon: ImageVector, val root: Route) {
    Home("Home", Octicons.Home24, Octicons.HomeFill24, Route.Home),
    Inbox("Inbox", Octicons.Inbox24, Octicons.Inbox24, Route.Inbox),
    Explore("Explore", Octicons.Telescope24, Octicons.TelescopeFill24, Route.Explore),
    Me("Profile", Octicons.Person24, Octicons.PersonFill24, Route.Me),
}

/** What is kept of an [AppNavigator] while the system has closed the app. */
@Serializable
internal data class SavedNavigation(val tab: AppTab, val stacks: Map<AppTab, List<Route>>) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        /** Names the kind of a route. The default, `type`, is also a property of some routes, and saving those would throw. */
        const val ROUTE_KEY = "route"
        private val json = Json { classDiscriminator = ROUTE_KEY }

        /** Returns null when [text] was written by a version of the app with other routes. */
        fun decode(text: String): SavedNavigation? = runCatching { json.decodeFromString<SavedNavigation>(text) }.getOrNull()
    }
}

/** How the current screen came up, which decides how it is animated. */
enum class ScreenChange {
    /** Another page opened on top, or the one on top closed. */
    Page,

    /** Another tab of the app. */
    Tab,

    /** A page that takes the place of a similar one, such as the next tab of a repository. */
    Swap,
}

/** Links and saved stacks can open repository Settings without visiting the repository first. */
private fun MutableList<Route>.addPage(route: Route) {
    if (route is Route.RepoSettings && lastOrNull()?.belongsTo(route.repo) != true) add(Route.Repo(route.repo))
    add(route)
}

/** Keeps one stack of screens per tab. */
class AppNavigator(
    initialTab: AppTab,
    val stacks: Map<AppTab, SnapshotStateList<Route>>,
    private val platform: PlatformActions,
    private val settings: AppSettings,
    private val sessions: SessionProvider,
) : Navigator {
    var tab by mutableStateOf(initialTab)
        private set

    var lastChange = ScreenChange.Page
        private set

    private val stack get() = stacks.getValue(tab)

    val canGoBack get() = stack.size > 1 || tab != AppTab.Home

    private val reselections = MutableSharedFlow<Route>(extraBufferCapacity = 1)
    override val tabReselections = reselections.asSharedFlow()

    /** Tapping the current tab returns to its first screen, then scrolls that screen to the top. */
    fun selectTab(target: AppTab) {
        val isOther = target != tab
        lastChange = if (isOther) ScreenChange.Tab else ScreenChange.Page
        when {
            isOther -> tab = target
            stack.size > 1 -> stack.removeRange(1, stack.size)
            else -> reselections.tryEmit(target.root)
        }
    }

    override fun navigate(route: Route) {
        val target = AppTab.entries.firstOrNull { it.root == route }
        when {
            target != null -> {
                lastChange = if (target != tab) ScreenChange.Tab else ScreenChange.Page
                tab = target
                stack.removeRange(1, stack.size)
            }
            // Tapping twice must not open a screen twice.
            stack.last() != route -> {
                lastChange = ScreenChange.Page
                stack.addPage(route)
            }
        }
    }

    override fun replace(route: Route) {
        if (stack.size == 1 || (route is Route.RepoSettings && stack.last() !is Route.RepoSettings)) return navigate(route)
        // With the same page twice in a row, going back would seem to do nothing.
        if (stack[stack.lastIndex - 1] == route) return back()
        lastChange = ScreenChange.Swap
        stack[stack.lastIndex] = route
    }

    override fun backFrom(route: Route) {
        if (stack.last() == route) back()
    }

    override fun back() {
        val isFirst = stack.size == 1
        lastChange = if (isFirst) ScreenChange.Tab else ScreenChange.Page
        if (isFirst) tab = AppTab.Home else stack.removeAt(stack.lastIndex)
    }

    override fun closeRepo(repo: RepoId) {
        lastChange = ScreenChange.Page
        stacks.values.forEach { stack ->
            stack.removeAll { it.belongsTo(repo) }
            // The pages around those of the repository can be the same.
            for (index in stack.lastIndex downTo 1) if (stack[index] == stack[index - 1]) stack.removeAt(index)
        }
    }

    override fun openUrl(url: String) = if (settings.openLinksInApp.value) openInApp(url) else openInBrowser(url)

    /** Opens a link that was passed to this app on purpose, for example by a notification, whatever the settings say about links. */
    fun openInApp(url: String) {
        val route = GitHubLinks.parse(url, sessions.current().host.name)
        if (route != null) navigate(route) else openInBrowser(url)
    }

    override fun openInBrowser(url: String) = platform.openInBrowser(url)

    override fun share(url: String) = platform.share(url)

    override fun webUrl(route: Route): String? = route.webPath?.let { "${sessions.current().host.webUrl}/$it" }
}

@Composable
fun rememberAppNavigator(platform: PlatformActions, settings: AppSettings, sessions: SessionProvider): AppNavigator {
    fun create(tab: AppTab, stacks: Map<AppTab, List<Route>>) = AppNavigator(
        initialTab = tab,
        stacks = AppTab.entries.associateWith { tab ->
            val saved = stacks[tab]?.ifEmpty { null } ?: listOf(tab.root)
            buildList { saved.forEach { addPage(it) } }.toMutableStateList()
        },
        platform = platform,
        settings = settings,
        sessions = sessions,
    )
    val saver = remember {
        Saver<AppNavigator, String>(
            save = { SavedNavigation(it.tab, it.stacks.mapValues { (_, stack) -> stack.toList() }).encode() },
            restore = { text -> SavedNavigation.decode(text)?.let { create(it.tab, it.stacks) } },
        )
    }
    return rememberSaveable(saver = saver) { create(AppTab.Home, emptyMap()) }
}
