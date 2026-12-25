package io.github.kuucheen.bettergithub.feature.profile

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgSettingsSection
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.test.Test
import org.koin.dsl.module

/** Only owners can see these screens, so they show the made-up accounts of [answers]. */
@OptIn(ExperimentalTestApi::class)
class OwnerScreensTest {
    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val operation = (request.body as? TextContent)?.text?.let { Regex(""""operationName":"(\w+)"""").find(it)?.groupValues?.get(1) }
                    val body = answers[operation ?: request.url.encodedPath]
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single<SessionProvider> { SessionProvider { Session(GitHubHost.GitHubCom, "token", "test") } }
    }

    private fun show(route: Route, name: String, light: Boolean = false, act: ScreenTestScope.() -> Unit = {}) {
        val theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark
        screenTest(route, profileFeature, theme = theme, extraModule = fixtures) {
            waitForContent(settleMillis = 500)
            act()
            waitForContent(settleMillis = 200)
            screenshot(name)
        }
    }

    private fun show(section: OrgSettingsSection, light: Boolean = false) =
        show(Route.OrgSettings("octo-org", section.path), "settings-${section.name}", light)

    @Test fun me() = show(Route.Me, "me")

    @Test fun status() = show(Route.Me, "status", light = true) { compose.onNodeWithText("Edit status").performClick() }

    @Test fun menu() = show(Route.OrgSettings("octo-org"), "settings")

    @Test fun general() = show(OrgSettingsSection.General, light = true)

    @Test fun billing() = show(OrgSettingsSection.Billing)

    @Test fun memberPrivileges() = show(OrgSettingsSection.MemberPrivileges)

    @Test fun repositories() = show(OrgSettingsSection.Repositories, light = true)

    @Test fun copilot() = show(OrgSettingsSection.Copilot)

    @Test fun actions() = show(OrgSettingsSection.Actions, light = true)

    @Test fun webhooks() = show(OrgSettingsSection.Webhooks)

    @Test fun codeSecurity() = show(OrgSettingsSection.CodeSecurity, light = true)

    @Test fun secrets() = show(OrgSettingsSection.Secrets)

    @Test fun apps() = show(OrgSettingsSection.Apps, light = true)

    @Test fun auditLog() = show(OrgSettingsSection.AuditLog)

    @Test fun withoutAccess() = show(Route.OrgSettings("nobody", OrgSettingsSection.Webhooks.path), "settings-none", light = true)

    @Test fun teams() = show(Route.OrgTeams("octo-org"), "teams-member")

    @Test fun team() = show(Route.Team("octo-org", "docs"), "team", light = true)
}
