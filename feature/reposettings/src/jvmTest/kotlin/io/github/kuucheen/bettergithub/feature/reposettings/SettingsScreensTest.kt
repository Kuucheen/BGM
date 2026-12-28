package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation3.runtime.NavKey
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.test.Test
import kotlin.test.assertEquals
import org.koin.dsl.module

/** Only administrators can see these screens, so they show the made-up repository of [settingsAnswers]. */
@OptIn(ExperimentalTestApi::class)
class SettingsScreensTest {
    private val repo = RepoId("octo-org", "hello-world")

    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val operation = (request.body as? TextContent)?.text?.let { Regex(""""operationName":"(\w+)"""").find(it)?.groupValues?.get(1) }
                    val body = settingsAnswers[operation ?: request.url.encodedPath]
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single<SessionProvider> { SessionProvider { Session(GitHubHost.GitHubCom, "token", "test") } }
    }

    private fun show(path: String?, light: Boolean = false, tall: Boolean = false, name: String = path ?: "menu", act: ScreenTestScope.() -> Unit = {}) {
        screenTest(
            Route.RepoSettings(repo, path), reposettingsFeature, theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark,
            heightDp = if (tall) 2400 else 891, extraModule = fixtures,
        ) {
            waitForContent(settleMillis = 400)
            act()
            waitForContent(settleMillis = 200)
            screenshot(name.replace('/', '-'))
        }
    }

    @Test
    fun backLeadsToTheRepository() {
        val repository = Feature(
            module = module { },
            entries = {
                entry<Route.Repo> { RepoScaffold(it.repo, RepoTab.Code) { } }
                entry<Route.Actions> { RepoScaffold(it.repo, RepoTab.Actions) { } }
            },
        )
        screenTest(Route.Repo(repo), repository, reposettingsFeature, extraModule = fixtures) {
            waitForContent(settleMillis = 400)
            compose.onNodeWithText("Actions").performScrollTo().performClick()
            waitForContent(settleMillis = 200)
            compose.onNodeWithText("Settings").performScrollTo().performClick()
            waitForContent(settleMillis = 200)
            assertEquals(listOf<NavKey>(Route.Actions(repo), Route.RepoSettings(repo)), navigator.stack.toList())
            compose.onNodeWithContentDescription("Back").performClick()
            assertEquals(listOf<NavKey>(Route.Actions(repo)), navigator.stack.toList())
        }
    }

    @Test
    fun nothingLeadsBackToADeletedRepository() {
        screenTest(Route.User("mona"), reposettingsFeature, extraModule = fixtures) {
            listOf(Route.Repo(repo), Route.RepoSettings(repo), Route.RepoSettings(repo, "general")).forEach(navigator::navigate)
            waitForContent(settleMillis = 400)
            compose.onNode(hasText("Delete this repository") and hasClickAction()).performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("$repo")
            compose.onNode(hasText("Delete this repository") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
            waitForContent(settleMillis = 400)
            assertEquals(listOf<NavKey>(Route.User("mona"), Route.User(repo.owner)), navigator.stack.toList())
        }
    }

    @Test fun menu() = show(null)

    @Test fun general() = show("general", light = true, tall = true)

    @Test fun access() = show("access")

    @Test fun moderation() = show("interaction_limits", light = true)

    @Test fun branches() = show("branches")

    @Test fun protectionRule() = show("branches/BPR_1", tall = true)

    @Test fun rulesets() = show("rules", light = true)

    @Test fun ruleset() = show("rules/7", light = true, tall = true)

    @Test fun organizationRuleset() = show("rules/9")

    @Test fun newRuleset() = show("rules/new-push") {
        compose.onNodeWithText("Restrict file size").performScrollTo().performClick()
    }

    @Test fun tags() = show("tag_protection")

    @Test fun actions() = show("actions", tall = true)

    @Test fun runners() = show("actions/runners", light = true)

    @Test fun secrets() = show("secrets")

    @Test fun variables() = show("secrets", light = true, name = "variables") { compose.onNodeWithText("Variables").performClick() }

    @Test fun newSecret() = show("secrets", name = "secrets-new") {
        compose.onNodeWithContentDescription("New secret").performClick()
    }

    @Test fun environments() = show("environments", light = true)

    @Test fun environment() = show("environments/production", tall = true)

    @Test fun webhooks() = show("hooks")

    @Test fun webhook() = show("hooks/12", light = true, tall = true)

    @Test fun deliveries() = show("hooks/12/deliveries")

    @Test fun delivery() = show("hooks/12/deliveries/100", light = true)

    @Test fun pages() = show("pages", tall = true)

    @Test fun deployKeys() = show("keys", light = true)

    @Test fun autolinks() = show("key_links")

    @Test fun properties() = show("custom-properties", light = true)

    @Test fun codeSecurity() = show("security_analysis", tall = true)
}
