package io.github.kuucheen.bettergithub.feature.copilot

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.module

/** Most accounts can't use these screens, so they show the made-up data of [answers]. */
@OptIn(ExperimentalTestApi::class)
class CopilotScreensTest {
    private val repo = RepoId("octo-org", "weather-app")

    private fun show(route: Route, name: String, light: Boolean = false, changed: Map<String, String> = emptyMap(), act: ScreenTestScope.() -> Unit = {}) {
        val github = FakeGitHub(Dispatchers.Default, answers + changed, scopes = "repo, read:org")
        val theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark
        screenTest(route, copilotFeature, theme = theme, extraModule = module { single<GitHubClient> { github.client } }) {
            waitForContent(settleMillis = 500)
            act()
            waitForContent(settleMillis = 500)
            screenshot(name)
        }
    }

    private fun ScreenTestScope.click(text: String) {
        compose.onNodeWithText(text).performClick()
        waitForContent(settleMillis = 300)
    }

    @Test fun tasks() = show(Route.AgentTasks(), "tasks")

    @Test fun tasksOfRepository() = show(Route.AgentTasks(repo), "tasks-repository", light = true)

    @Test fun task() = show(Route.AgentTask(repo, "t1"), "task")

    @Test fun waitingTask() = show(Route.AgentTask(repo, "t2"), "task-waiting", light = true)

    @Test fun newTask() = show(Route.AgentTasks(repo), "new-task") {
        click("New agent task")
        compose.onNodeWithText("Fix a bug, add a feature, write tests…").performTextInput("Show the wind speed next to the temperature.")
    }

    @Test fun automations() = show(Route.AgentTasks(repo), "automations", light = true) { click("Automations") }

    @Test fun automation() = show(Route.AgentTasks(repo), "automation") {
        click("Automations")
        click("Triage new issues")
    }

    @Test fun codespaces() = show(Route.Codespaces, "codespaces")

    @Test fun codespace() = show(Route.Codespaces, "codespace", light = true) { click("Radar layer") }

    @Test fun newCodespace() = show(Route.Codespaces, "new-codespace", light = true) {
        click("New codespace")
        click("Select a repository")
        click("$repo")
    }

    @Test fun secrets() = show(Route.Codespaces, "secrets", light = true) { click("Secrets") }

    @Test fun codespacesWithoutScope() = show(Route.Codespaces, "codespaces-scope", changed = mapOf("/user/codespaces" to "403"))

    @Test fun spaces() = show(Route.CopilotSpaces("octo-org", isOrg = true), "spaces", light = true)

    @Test fun space() = show(Route.CopilotSpace("octo-org", 3, isOrg = true), "space")

    @Test fun noTasks() = show(Route.AgentTasks(), "tasks-empty", light = true, changed = mapOf("/agents/tasks" to """{"tasks":[]}"""))

    @Test fun missingSpace() = show(Route.CopilotSpace("octo-org", 9, isOrg = true), "space-missing", light = true)
}
