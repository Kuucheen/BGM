package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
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
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.koin.dsl.bind
import org.koin.dsl.module

private const val USER = """{"id":583231,"login":"octocat","name":"The Octocat","avatar_url":"https://avatars.githubusercontent.com/u/583231?v=4"}"""
private const val CODE = """{"device_code":"d","user_code":"WDJB-MJHT","verification_uri":"https://github.com/login/device","expires_in":900,"interval":5}"""

/** Walks through the sign-in with made-up answers. */
@OptIn(ExperimentalTestApi::class)
class SignInScreensTest {
    private val fixtures = module {
        single { OAuthConfig("client") }
        single {
            HttpClient(
                MockEngine { request ->
                    when {
                        request.url.encodedPath == "/login/device/code" -> respond(CODE)
                        request.url.encodedPath == "/login/oauth/access_token" -> respond("""{"error":"authorization_pending"}""")
                        request.headers[HttpHeaders.Authorization].orEmpty().endsWith("revoked") -> respond("{}", HttpStatusCode.Unauthorized)
                        else -> respond(USER, headers = headersOf("X-OAuth-Scopes", "repo, workflow, notifications, user, gist"))
                    }
                },
            )
        }
    }

    private fun show(route: Route, name: String, light: Boolean = false, act: ScreenTestScope.() -> Unit = {}) {
        val theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark
        screenTest(route, authFeature, theme = theme, extraModule = fixtures) {
            settle()
            act()
            screenshot(name)
        }
    }

    private fun ScreenTestScope.settle() = waitForContent(timeoutMillis = 3_000, settleMillis = 500)

    private fun ScreenTestScope.tap(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    private fun ScreenTestScope.submitToken(token: String) {
        tap("Use a personal access token")
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput(token)
        tap("Sign in")
    }

    @Test fun start() = show(Route.SignIn(), "start")

    @Test fun startLight() = show(Route.SignIn(addAccount = true), "start-light", light = true)

    @Test fun device() = show(Route.SignIn(), "device") { tap("Sign in with GitHub") }

    @Test fun server() = show(Route.SignIn(), "server", light = true) { tap("Use another server") }

    @Test fun token() = show(Route.SignIn(), "token", light = true) { tap("Use a personal access token") }

    @Test fun rejectedToken() = show(Route.SignIn(), "token-rejected") { submitToken("ghp_" + "a".repeat(36) + "revoked") }

    @Test fun missingPermissions() = show(Route.SignIn(addAccount = true), "review") {
        submitToken("ghp_" + "a".repeat(36))
        compose.onNodeWithText("Almost done").assertExists()
    }

    @Test
    fun accounts() = screenTest(
        Route.Accounts,
        authFeature,
        extraModule = module {
            includes(fixtures)
            single { AccountManager(get(), get(), get(), get()).also { runBlocking { it.signIn(GitHubHost.GitHubCom, "a".repeat(40)) } } } bind SessionProvider::class
        },
    ) {
        settle()
        screenshot("accounts")
        compose.onNodeWithText("Add account").performClick()
        assertEquals(Route.SignIn(addAccount = true), navigator.stack.last())
    }
}
