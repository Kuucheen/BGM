package io.github.kuucheen.bettergithub.app

import com.russhwolf.settings.PropertiesSettings
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class AppNavigatorTest {
    private val repo = Route.Repo(RepoId("cli", "cli"))
    private val issue = Route.Issue(repo.repo, 1)
    private val browser = mutableListOf<String>()
    private val settings = AppSettings(PropertiesSettings(Properties()))
    private val navigator = AppNavigator(
        initialTab = AppTab.Home,
        stacks = AppTab.entries.associateWith { androidx.compose.runtime.mutableStateListOf(it.root) },
        platform = object : PlatformActions {
            override fun openInBrowser(url: String) { browser += url }
            override fun share(url: String) = Unit
        },
        settings = settings,
        sessions = { Session(GitHubHost.GitHubCom, null, "test") },
    )

    private fun stack() = navigator.stacks.getValue(navigator.tab).toList()

    @Test
    fun tabsKeepTheirPages() {
        navigator.navigate(repo)
        navigator.selectTab(AppTab.Explore)
        assertEquals(listOf<Route>(Route.Explore), stack())
        navigator.selectTab(AppTab.Home)
        assertEquals(listOf(Route.Home, repo), stack())
        navigator.selectTab(AppTab.Home)
        assertEquals(listOf<Route>(Route.Home), stack())
    }

    @Test
    fun onlyReselectingTheRootRequestsScrolling() = runBlocking {
        val events = mutableListOf<Route>()
        val observer = launch(start = CoroutineStart.UNDISPATCHED) { navigator.tabReselections.collect { events.add(it) } }
        navigator.selectTab(AppTab.Inbox)
        navigator.navigate(issue)
        navigator.selectTab(AppTab.Inbox)
        yield()
        assertTrue(events.isEmpty())
        navigator.selectTab(AppTab.Inbox)
        yield()
        assertEquals(listOf<Route>(Route.Inbox), events)
        observer.cancelAndJoin()
    }

    @Test
    fun backLeadsThroughTheTabToHome() {
        navigator.selectTab(AppTab.Inbox)
        navigator.navigate(issue)
        navigator.navigate(issue)
        assertEquals(listOf(Route.Inbox, issue), stack())
        navigator.back()
        assertEquals(AppTab.Inbox, navigator.tab)
        navigator.back()
        assertEquals(AppTab.Home, navigator.tab)
        assertFalse(navigator.canGoBack)
    }

    @Test
    fun onlyReplacedPagesAreSwapped() {
        navigator.navigate(repo)
        assertEquals(ScreenChange.Page, navigator.lastChange)
        navigator.replace(issue)
        assertEquals(ScreenChange.Swap, navigator.lastChange)
        assertEquals(listOf(Route.Home, issue), stack())
        navigator.back()
        assertEquals(ScreenChange.Page, navigator.lastChange)
        navigator.selectTab(AppTab.Inbox)
        assertEquals(ScreenChange.Tab, navigator.lastChange)
    }

    @Test
    fun repositorySettingsKeepTheSelectedTabAboveTheProfile() {
        navigator.selectTab(AppTab.Me)
        navigator.navigate(repo)
        val insights = Route.Insights(repo.repo)
        navigator.replace(insights)
        navigator.replace(Route.RepoSettings(repo.repo))
        navigator.navigate(Route.RepoSettings(repo.repo, "general"))
        navigator.back()
        assertEquals(listOf<Route>(Route.Me, insights, Route.RepoSettings(repo.repo)), stack())
        navigator.backFrom(Route.RepoSettings(repo.repo))
        navigator.backFrom(Route.RepoSettings(repo.repo))
        assertEquals(listOf<Route>(Route.Me, insights), stack())
        navigator.back()
        assertEquals(listOf<Route>(Route.Me), stack())
    }

    @Test
    fun repositorySettingsLinksLeadBackThroughTheRepository() {
        navigator.selectTab(AppTab.Me)
        navigator.openInApp("https://github.com/cli/cli/settings")
        navigator.back()
        assertEquals(listOf<Route>(Route.Me, repo), stack())
        navigator.openInApp("https://github.com/CLI/cli/settings/actions")
        navigator.back()
        assertEquals(listOf<Route>(Route.Me, repo), stack())
    }

    @Test
    fun replacingWithThePageBelowLeadsBackToIt() {
        navigator.navigate(repo)
        navigator.navigate(issue)
        navigator.replace(repo)
        assertEquals(listOf(Route.Home, repo), stack())
        assertEquals(ScreenChange.Page, navigator.lastChange)
    }

    @Test
    fun deletedRepositoriesLeaveTheHistoryOfAllTabs() {
        val owner = Route.User("cli")
        val other = Route.Repo(RepoId("cli", "browser"))
        navigator.selectTab(AppTab.Explore)
        listOf(other, issue).forEach(navigator::navigate)
        navigator.selectTab(AppTab.Home)
        listOf(owner, repo, owner, Route.Repo(RepoId("CLI", "cli")), Route.RepoSettings(repo.repo)).forEach(navigator::navigate)
        navigator.closeRepo(repo.repo)
        navigator.navigate(owner)
        assertEquals(listOf(Route.Home, owner), stack())
        assertEquals(ScreenChange.Page, navigator.lastChange)
        assertEquals(listOf(Route.Explore, other), navigator.stacks.getValue(AppTab.Explore).toList())
    }

    @Test
    fun pagesThatAreTabsOpenTheTab() {
        navigator.navigate(repo)
        navigator.navigate(Route.Inbox)
        assertEquals(AppTab.Inbox, navigator.tab)
        assertTrue(navigator.canGoBack)
    }

    @Test
    fun linksOpenInTheAppIfItKnowsThemAndTheUserWantsIt() {
        navigator.openUrl("https://github.com/cli/cli/issues/1")
        navigator.openUrl("https://github.com/pricing")
        settings.openLinksInApp.value = false
        navigator.openUrl("https://github.com/cli/cli")
        assertEquals(listOf(Route.Home, issue), stack())
        assertEquals(listOf("https://github.com/pricing", "https://github.com/cli/cli"), browser)
    }

    @Test
    fun linksPassedToTheAppStayInTheApp() {
        settings.openLinksInApp.value = false
        navigator.openUrl("https://github.com/cli/cli")
        assertEquals(listOf("https://github.com/cli/cli"), browser)
        navigator.openInApp("https://github.com/cli/cli/issues/1")
        assertEquals(listOf(Route.Home, issue), stack())
        assertEquals(1, browser.size)
    }
}
