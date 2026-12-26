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
