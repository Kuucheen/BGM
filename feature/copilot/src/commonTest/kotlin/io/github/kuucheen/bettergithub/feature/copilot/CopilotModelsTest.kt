package io.github.kuucheen.bettergithub.feature.copilot

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.copilot.automations.AutomationsModel
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.CodespaceFilter
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.CodespaceState
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.CodespacesModel
import io.github.kuucheen.bettergithub.feature.copilot.spaces.LinkedResource
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpaceModel
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpaceRole
import io.github.kuucheen.bettergithub.feature.copilot.tasks.AgentTaskModel
import io.github.kuucheen.bettergithub.feature.copilot.tasks.TaskState
import io.github.kuucheen.bettergithub.feature.copilot.tasks.followUp
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class CopilotModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = RepoId("octo-org", "octo-repo")

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun aTaskFindsItsRepositoryAndPullRequest() = runTest(dispatcher) {
        val github = FakeGitHub(
            dispatcher,
            mapOf(
                "/agents/tasks/t1" to """{"id":"t1","state":"completed","created_at":"2026-01-01T10:00:00Z","repository":{"id":5},"creator":{"id":9},
                    "artifacts":[{"provider":"github","type":"pull","data":{"id":1,"global_id":"PR_1"}}],
                    "sessions":[{"id":"s1","state":"completed","created_at":"2026-01-01T10:00:00Z","completed_at":"2026-01-01T10:09:00Z","prompt":"\nFix the crash\nPlease"}]}""",
                "/repositories/5" to """{"full_name":"octo-org/octo-repo"}""",
                "/user/9" to """{"id":9,"login":"octocat","avatar_url":""}""",
                "PullsById" to """{"data":{"nodes":[{"__typename":"PullRequest","id":"PR_1","number":12,"title":"Fix crash","state":"OPEN","isDraft":true,
                    "additions":3,"deletions":1,"baseRefName":"main","headRefName":"copilot/fix","repository":{"name":"octo-repo","owner":{"login":"octo-org"}}}]}}""",
            ),
        )
        val model = AgentTaskModel(null, "t1", github.client)
        model.task.state
        advanceUntilIdle()
        val task = assertNotNull(model.task.state.value.valueOrNull)
        assertEquals("Fix the crash", task.title)
        assertEquals("octocat", task.creator?.login)
        assertEquals(12, task.pull?.number)
        assertEquals("copilot/fix", task.followUp()?.headBranch)
        assertNull(task.copy(state = TaskState.InProgress).followUp())
    }

    @Test
    fun aCodespaceThatCannotStartIsShownAsStoppedAgain() = runTest(dispatcher) {
        val github = FakeGitHub(
            dispatcher,
            mapOf("/user/codespaces" to codespaces(codespaceJson("demo", "Shutdown")), "POST /user/codespaces/demo/start" to "402"),
        )
        val model = CodespacesModel(github.client)
        fun state() = model.codespaces.state.value.items.single().state
        model.codespaces.state
        advanceUntilIdle()
        model.start(model.codespaces.state.value.items.single())
        runCurrent()
        assertEquals(CodespaceState.Starting, state())
        advanceUntilIdle()
        assertEquals(CodespaceState.Shutdown, state())
        assertEquals(listOf("POST /user/codespaces/demo/start"), github.changes)
    }

    @Test
    fun ownersUseTheAddressesOfTheirOrganization() = runTest(dispatcher) {
        val github = FakeGitHub(dispatcher, mapOf("/orgs/octo-org/codespaces" to codespaces(codespaceJson("demo", "Available")), "DELETE /orgs/octo-org/members/octocat/codespaces/demo" to "202"))
        val model = CodespacesModel(github.client)
        model.setFilter(CodespaceFilter(organization = "octo-org"))
        advanceUntilIdle()
        model.delete(model.codespaces.state.value.items.single())
        advanceUntilIdle()
        assertEquals(listOf("DELETE /orgs/octo-org/members/octocat/codespaces/demo"), github.changes)
        assertEquals(emptyList(), model.codespaces.state.value.items)
    }

    @Test
    fun exportsAreFollowedUntilTheyAreDone() = runTest(dispatcher) {
        val github = FakeGitHub(
            dispatcher,
            mapOf(
                "/user/codespaces" to codespaces(codespaceJson("demo", "Available")),
                "POST /user/codespaces/demo/exports" to """{"state":"in_progress","id":"latest"}""",
                "/user/codespaces/demo/exports/latest" to """{"state":"succeeded","branch":"codespace-demo","id":"latest"}""",
            ),
        )
        val model = CodespacesModel(github.client)
        model.codespaces.state
        advanceUntilIdle()
        var branch: String? = null
        model.export(model.codespaces.state.value.items.single()) { branch = it }
        advanceUntilIdle()
        assertEquals("codespace-demo", branch)
    }

    @Test
    fun automationsRunWithTheirContext() = runTest(dispatcher) {
        val automation = """{"id":"a1","name":"Triage","enabled":true,"updated_at":"2026-01-01T10:00:00Z","triggers":{},"prompt":"Triage"}"""
        val path = "/agents/repos/$repo/automations"
        val github = FakeGitHub(
            dispatcher,
            mapOf(
                path to """{"total_count":1,"automations":[$automation]}""",
                "$path/a1" to automation,
                "$path/configuration" to """{"can_manage_automations":true}""",
                "POST $path/a1/tasks" to """{"task_id":"t9","automation_id":"a1","event":"manual"}""",
            ),
        )
        val model = AutomationsModel(repo, github.client)
        model.automations.state
        advanceUntilIdle()
        model.open(model.automations.state.value.items.single())
        advanceUntilIdle()
        val open = assertNotNull(model.open.value)
        assertEquals(true, open.canManage)
        var started: Route.AgentTask? = null
        model.run(open.automation, " only bugs ") { started = it }
        advanceUntilIdle()
        assertEquals(Route.AgentTask(repo, "t9"), started)
        assertEquals("""POST $path/a1/tasks {"event":"manual","context":"only bugs"}""", github.changes.single())
    }

    @Test
    fun sourcesAndRolesOfASpaceAreChanged() = runTest(dispatcher) {
        val path = "/orgs/octo-org/copilot-spaces/3"
        val github = FakeGitHub(
            dispatcher,
            mapOf(
                path to """{"id":1,"number":3,"name":"Docs","base_role":"reader","updated_at":"2026-01-01T10:00:00Z"}""",
                "$path/resources" to """{"resources":[]}""",
                "$path/collaborators" to """{"collaborators":[{"id":4,"slug":"writers","name":"Writers","actor_type":"Team","role":"writer"}]}""",
                "RepositoryId" to """{"data":{"repository":{"__typename":"Repository","id":"R_5","databaseId":5,"name":"octo-repo","isPrivate":false,
                    "owner":{"login":"octo-org","avatarUrl":""},"defaultBranchRef":{"name":"main"}}}}""",
                "POST $path/resources" to """{"id":8,"resource_type":"repository","metadata":{"repository_id":5}}""",
                "/repositories/5" to """{"full_name":"octo-org/octo-repo"}""",
                "DELETE $path/collaborators/Team/writers" to "204",
            ),
        )
        val model = SpaceModel(Route.CopilotSpace("octo-org", 3, isOrg = true), github.client)
        fun details() = assertNotNull(model.details.state.value.valueOrNull)
        model.details.state
        advanceUntilIdle()
        model.addLink(LinkedResource(repo, "repository")) {}
        advanceUntilIdle()
        assertEquals("octo-org/octo-repo", details().resources.single().title)
        model.setRole(details().collaborators!!.single(), SpaceRole.None)
        advanceUntilIdle()
        assertEquals(emptyList(), details().collaborators)
        assertEquals(
            listOf("""POST $path/resources {"resource_type":"repository","metadata":{"repository_id":5}}""", "DELETE $path/collaborators/Team/writers"),
            github.changes,
        )
    }

    private fun codespaces(vararg entries: String) = """{"total_count":${entries.size},"codespaces":[${entries.joinToString(",")}]}"""
}
