package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import org.koin.dsl.bind
import org.koin.dsl.module

/** Everything here belongs to an account, so these tests show made-up answers instead of real data. */
@OptIn(ExperimentalTestApi::class)
class SettingsScreensTest {
    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val body = answers[request.url.encodedPath]
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single { AccountManager(get(), get(), get(), get()).also { runBlocking { it.signIn(GitHubHost.GitHubCom, "token") } } } bind SessionProvider::class
        single { AppInfo("0.1.0", openLinkSettings = {}) }
    }

    private fun show(route: Route, name: String, light: Boolean = false, act: ScreenTestScope.() -> Unit = {}) {
        val theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark
        screenTest(route, settingsFeature, theme = theme, extraModule = fixtures) {
            waitForContent(settleMillis = 600)
            act()
            screenshot(name)
        }
    }

    @Test fun settings() = show(Route.Settings, "settings")

    @Test fun settingsEnd() = show(Route.Settings, "settings-end", light = true) {
        compose.onNodeWithText("About").performScrollTo()
        waitForContent(settleMillis = 100)
    }

    @Test fun code() = show(Route.Settings, "code") {
        compose.onNodeWithText("Code").performClick()
        waitForContent(settleMillis = 400)
    }

    @Test fun appIcon() = show(Route.Settings, "app-icon", light = true) {
        compose.onNodeWithText("App icon").performClick()
        waitForContent(settleMillis = 400)
        compose.onNodeWithText("Indigo").performClick()
        waitForContent(settleMillis = 200)
        // The row behind the sheet shows the choice too.
        compose.onNode(hasText("Indigo") and isSelectable()).assertIsSelected()
        compose.onNode(hasText("Indigo") and hasText("App icon")).assertExists()
    }

    @Test fun rateLimit() = show(Route.Settings, "limits", light = true) {
        compose.onNodeWithText("API rate limit").performScrollTo().performClick()
        waitForContent(settleMillis = 400)
    }

    @Test fun appearance() = show(Route.Appearance, "appearance", light = true)

    @Test fun about() = show(Route.About, "about")

    @Test fun editProfile() = show(Route.EditProfile, "profile", light = true)

    @Test fun emails() = show(Route.Emails, "emails")

    @Test fun keys() = show(Route.Keys, "keys", light = true)

    @Test fun addKey() = show(Route.Keys, "add-key") {
        compose.onNodeWithContentDescription("New key").performClick()
        waitForContent(settleMillis = 200)
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("ssh-ed25519 AAAA")
        compose.onNodeWithText("Add key").performClick()
        waitForContent(settleMillis = 200)
    }

    @Test fun blockedUsers() = show(Route.BlockedUsers, "blocked")

    @Test fun socialAccounts() = show(Route.SocialAccounts, "social", light = true)

    @Test fun invitations() = show(Route.Invitations, "invitations")

    @Test fun savedReplies() = show(Route.SavedReplies, "replies", light = true)

    @Test fun billing() = show(Route.Billing, "billing")

    @Test fun billingLight() = show(Route.Billing, "billing-light", light = true)
}
