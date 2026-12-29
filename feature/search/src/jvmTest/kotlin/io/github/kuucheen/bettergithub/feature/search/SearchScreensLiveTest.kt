package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.Settings
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.ktor.client.HttpClient
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import org.koin.core.context.GlobalContext.get as getKoin
import org.koin.dsl.module

@OptIn(ExperimentalTestApi::class)
class SearchScreensLiveTest {
    private fun screen(
        route: Route,
        name: String,
        light: Boolean = false,
        heightDp: Int = 891,
        before: ScreenTestScope.() -> Unit = {},
    ) = liveScreenTest(
        route,
        searchFeature,
        theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark,
        heightDp = heightDp,
        extraModule = module {
            single<Settings> { PropertiesSettings(Properties()) }
            single<HttpClient> { proxyWithFixtures(mapOf("StarredRepositories" to starred())) }
        },
    ) {
        waitForContent()
        before()
        screenshot(name)
    }

    /** The stars of somebody who likes command line tools and Kotlin. */
    private fun starred(): String {
        fun repository(owner: String, name: String, avatar: Int, tag: String, vararg topics: String) = """
            {"__typename":"Repository","name":"$name","owner":{"__typename":"Organization","login":"$owner","avatarUrl":"https://avatars.githubusercontent.com/u/$avatar"},
            "primaryLanguage":{"name":"Kotlin"},"repositoryTopics":{"nodes":[${topics.joinToString { """{"topic":{"name":"$it"}}""" }}]},
            "latestRelease":{"name":"","tagName":"$tag","publishedAt":"${Clock.System.now() - 2.days}","isPrerelease":false}}
        """
        val repositories = listOf(
            repository("cli", "cli", 59704711, "v2.90.0", "cli", "golang"),
            repository("JetBrains", "compose-multiplatform", 878437, "v1.12.0", "kotlin", "compose"),
            repository("square", "okio", 82592, "3.18.0", "kotlin", "cli"),
            repository("primer", "react", 7143434, "v38.5.0", "react", "design-system"),
        )
        return """{"data":{"viewer":{"starredRepositories":{"nodes":[${repositories.joinToString()}]}}}}"""
    }

    @Test
    fun results() {
        val searches = listOf(
            Triple(SearchType.Repositories, "markdown language:kotlin stars:>100", false),
            Triple(SearchType.Code, "LazyColumn repo:JetBrains/compose-multiplatform", false),
            Triple(SearchType.Issues, "crash repo:cli/cli is:open", true),
            Triple(SearchType.PullRequests, "focus repo:primer/react", false),
            Triple(SearchType.Discussions, "compiler repo:vercel/next.js", true),
            Triple(SearchType.Users, "mislav", true),
            Triple(SearchType.Organizations, "jetbrains", false),
            Triple(SearchType.Commits, "fix crash repo:cli/cli", true),
            Triple(SearchType.Topics, "kotlin", false),
        )
        searches.forEach { (type, query, light) -> screen(Route.Search(query, type), "search-${type.name.lowercase()}", light) }
    }

    @Test
    fun invalidSearch() = screen(Route.Search("kotlin stars:many", SearchType.Repositories), "search-invalid", light = true)

    @Test
    fun clearingAndCancellingKeepsResults() = screen(Route.Search("markdown language:kotlin stars:>100"), "search-restored") {
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("Search or jump to…").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("markdown language:kotlin stars:>100").assertExists()
        compose.onNodeWithContentDescription("Save this search").assertExists()
    }

    @Test
    fun resultTabsKeepTheirPlace() = screen(Route.Search("markdown language:kotlin stars:>100"), "search-scrolled") {
        fun results() = compose.onNode(hasScrollToIndexAction())
        fun offset() = results().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        results().performScrollToIndex(6)
        val before = offset()
        assertTrue(before > 0f)
        compose.onNodeWithText("Issues").performClick()
        compose.onNodeWithText("Repositories").performClick()
        assertEquals(before, offset())
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(before, offset())
    }

    @Test
    fun searchInsideRecentRepository() = liveScreenTest(Route.Search(), searchFeature) {
        val recents = getKoin().get<RecentStore>()
        recents.add(RecentStore.REPOSITORIES, "cli/cli")
        compose.waitForIdle()
        screenshot("search-jump")
        compose.onNodeWithContentDescription("Search in cli/cli").performClick()
        screenshot("search-repository")
        compose.onNodeWithText("repo:cli/cli ").assertIsFocused().performTextInput("crash")
        compose.onNodeWithText("In cli/cli").assertExists()
        compose.onNodeWithText("In all of GitHub").assertExists()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNodeWithText("cli/cli").performClick()
        assertEquals(Route.Repo(RepoId("cli", "cli")), navigator.stack.last())
    }

    @Test
    fun clearHistoryLeavesSavedSearches() = liveScreenTest(Route.Search(), searchFeature, widthDp = 320) {
        val recents = getKoin().get<RecentStore>()
        val saved = SavedSearch("repo:cli/cli is:open", SearchType.Issues)
        val recent = SavedSearch("markdown language:kotlin", SearchType.Repositories)
        recents.add(SavedSearch.SAVED, saved.serialize())
        recents.add(RecentStore.SEARCHES, recent.serialize())
        compose.waitForIdle()
        screenshot("search-history")
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText(recent.query).assertExists()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText(recent.query).assertDoesNotExist()
        compose.onNodeWithText(saved.query).assertExists()
        compose.onNodeWithContentDescription("Remove ${saved.query}").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText(saved.query).assertExists()
        compose.onNodeWithContentDescription("Remove ${saved.query}").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText(saved.query).assertDoesNotExist()
    }

    @Test
    fun jumpToNumberedSubject() = screen(Route.Search("repo:cli/cli #9000", startEditing = true), "search-number") {
        compose.onNodeWithText("Jump to cli/cli#9000").assertExists()
    }

    @Test
    fun suggestions() = screen(Route.Search("okio repo:square/okio", SearchType.Issues), "search-suggestions", light = true) {
        compose.onNodeWithText("okio repo:square/okio").performClick()
        waitForContent()
    }

    @Test
    fun explore() = listOf(true, false).forEach { light ->
        screen(Route.Explore, "explore${if (light) "-light" else ""}", light, heightDp = 2600)
    }

    @Test
    fun collection() = screen(Route.Explore, "explore-collection", heightDp = 3000) {
        // The section only appears once it is loaded.
        val card = hasClickAction() and hasText("projects", substring = true)
        compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodes(card).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(card).onFirst().performClick()
        waitForContent()
    }

    @Test
    fun topics() {
        screen(Route.Topic("react"), "topic")
        screen(Route.Topic("awesome"), "topic-light", light = true)
        screen(Route.Topic("kotlin-coroutines-flow"), "topic-plain", light = true)
    }

    @Test
    fun trending() = listOf(true, false).forEach { light -> screen(Route.Trending, "trending${if (light) "-light" else ""}", light) }
}
