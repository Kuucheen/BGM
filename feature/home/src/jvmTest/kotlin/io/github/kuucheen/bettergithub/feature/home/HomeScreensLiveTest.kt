package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.Settings
import io.github.kuucheen.bettergithub.core.data.InMemorySecureStore
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.data.SecureStore
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.ktor.client.HttpClient
import java.util.Properties
import kotlin.test.Test
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import org.koin.dsl.module

@OptIn(ExperimentalTestApi::class)
class HomeScreensLiveTest {
    /** Shows the public feed of somebody who follows many people, with some favorites. */
    private val account = module {
        // Restoring an account requires a secure store entry, even with the read-only proxy.
        single<SecureStore> { InMemorySecureStore().apply { put("token:887@github.com", "test") } }
        single<HttpClient> { proxyWithFixtures(fixtures) }
        single<Settings> {
            val host = """{"webUrl":"https://github.com","apiUrl":"https://api.github.com","graphqlUrl":"https://api.github.com/graphql","uploadUrl":"https://uploads.github.com"}"""
            val user = """{"host":$host,"userId":887,"login":"mislav","name":"Mislav","avatarUrl":"https://avatars.githubusercontent.com/u/887"}"""
            PropertiesSettings(Properties()).apply {
                putString("accounts", """{"accounts":[$user],"activeId":"887@github.com"}""")
                putString("recent:887@github.com:${RecentStore.FAVORITES}", repositories("cli/cli", "primer/react"))
                putString("recent:887@github.com:${RecentStore.REPOSITORIES}", repositories("square/okio", "JetBrains/kotlin"))
            }
        }
    }

    /** What GitHub only tells about the signed-in user. */
    private val fixtures = mapOf(
        "WorkCounts" to """
            {"data":{"viewer":{"repositories":{"totalCount":214},"organizations":{"totalCount":7},"starredRepositories":{"totalCount":1830},
            "gists":{"totalCount":96},"repositoryDiscussions":{"totalCount":3}},
            "issues":{"issueCount":12},"pulls":{"issueCount":5},"reviewRequests":{"issueCount":2}}}
        """,
        "ProjectCount" to """{"data":{"viewer":{"projectsV2":{"totalCount":4}}}}""",
        "/user/codespaces" to """{"total_count":1,"codespaces":[]}""",
        "/agents/tasks" to """{"total_active_count":0,"tasks":[]}""",
        "NeedsAttention" to """
            {"data":{
            "reviewRequests":{"nodes":[${pull("cli/cli", 9120, "Add a flag for choosing the merge method in `pr merge`", author = "octocat")}]},
            "pulls":{"nodes":[
                ${pull("primer/react", 5301, "Keep focus inside of the overlay", checks = "FAILURE")},
                ${pull("square/okio", 1480, "Document the behavior of timeouts", review = "CHANGES_REQUESTED")},
                ${pull("cli/cli", 9001, "Print the URL after creating an issue", review = "APPROVED")}
            ]},
            "issues":{"nodes":[{"__typename":"Issue","number":42,"title":"Crash when the configuration is empty","updatedAt":"2026-12-20T10:00:00Z",
            ${repository("cli/cli")}}]}}}
        """,
    )

    private fun repository(name: String) =
        """"repository":{"name":"${name.substringAfter('/')}","owner":{"__typename":"Organization","login":"${name.substringBefore('/')}"}}"""

    private fun pull(repo: String, number: Int, title: String, author: String = "mislav", checks: String = "SUCCESS", review: String = "REVIEW_REQUIRED") = """
        {"__typename":"PullRequest","number":$number,"title":"$title","isDraft":false,"isInMergeQueue":false,"updatedAt":"2026-12-24T10:00:00Z",
        "reviewDecision":"$review","mergeable":"MERGEABLE","mergeStateStatus":"CLEAN","author":{"__typename":"User","login":"$author"},
        ${repository(repo)},"statusCheckRollup":{"state":"$checks"}}
    """

    private fun repositories(vararg names: String) = buildJsonArray { names.forEach { add(it) } }.toString()

    @Test
    fun home() = liveScreenTest(Route.Home, homeFeature, heightDp = 1500, extraModule = account) {
        waitForContent()
        screenshot("home")
    }

    @Test
    fun activity() = liveScreenTest(Route.Home, homeFeature, theme = PrimerThemeName.Light, extraModule = account) {
        waitForContent()
        repeat(2) { compose.onAllNodes(hasScrollToNodeAction()).onFirst().performTouchInput { swipeUp() } }
        waitForContent()
        screenshot("home-activity")
    }

    @Test
    fun customize() = liveScreenTest(Route.Home, homeFeature, theme = PrimerThemeName.Light, extraModule = account) {
        waitForContent()
        compose.onNodeWithContentDescription("Customize home").performClick()
        waitForContent()
        screenshot("home-customize")
    }
}
