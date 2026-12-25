package io.github.kuucheen.bettergithub.feature.copilot

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.feature.copilot.automations.describeTrigger
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.Codespace
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.NewCodespace
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.Region
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.SubjectInfo
import io.github.kuucheen.bettergithub.feature.copilot.shared.mergeFirstPage
import io.github.kuucheen.bettergithub.feature.copilot.shared.repositorySearch
import io.github.kuucheen.bettergithub.feature.copilot.spaces.LinkedResource
import io.github.kuucheen.bettergithub.feature.copilot.spaces.ResourceResponse
import io.github.kuucheen.bettergithub.feature.copilot.spaces.Space
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpaceDraft
import io.github.kuucheen.bettergithub.feature.copilot.spaces.parseResource
import io.github.kuucheen.bettergithub.feature.copilot.spaces.toDraft
import io.github.kuucheen.bettergithub.feature.copilot.spaces.toResource
import io.github.kuucheen.bettergithub.feature.copilot.tasks.NewTask
import io.github.kuucheen.bettergithub.feature.copilot.tasks.TaskResponse
import io.github.kuucheen.bettergithub.feature.copilot.tasks.customAgentId
import io.github.kuucheen.bettergithub.feature.copilot.tasks.describe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject

class CopilotLogicTest {
    private val repo = RepoId("octo-org", "octo-repo")

    private inline fun <reified T> parse(json: String): T = GitHubClient.json.decodeFromString<T>(json)

    @Test
    fun aNewTaskOnlySendsWhatWasChosen() {
        assertEquals("""{"prompt":"Fix it","create_pull_request":true}""", NewTask(" Fix it\n", repo).body().toString())
        val task = NewTask("Fix it", repo, baseBranch = "main", customAgent = "reviewer", model = "gpt-5.4", createPull = false)
        assertEquals(
            """{"prompt":"Fix it","base_ref":"main","custom_agent":"reviewer","model":"gpt-5.4","create_pull_request":false}""",
            task.body().toString(),
        )
    }

    @Test
    fun aFollowUpContinuesOnItsBranch() {
        val task = NewTask("Add tests", repo, baseBranch = "main", headBranch = "copilot/fix")
        assertEquals("""{"prompt":"Add tests","base_ref":"main","head_ref":"copilot/fix"}""", task.body().toString())
    }

    @Test
    fun usageIsReadable() {
        assertEquals("1.5 AI credits", TaskResponse.Usage("ai_credits", 1_500_000_000.0).describe())
        assertEquals("1 premium request", TaskResponse.Usage("premium_requests", 1.0).describe())
        assertEquals("0.05 premium requests", TaskResponse.Usage("premium_requests", 0.05).describe())
    }

    @Test
    fun customAgentsAreNamedAfterTheirFile() {
        assertEquals("reviewer", customAgentId("reviewer.agent.md"))
        assertEquals("reviewer", customAgentId("reviewer.md"))
        assertNull(customAgentId("README.md"))
        assertNull(customAgentId("icon.png"))
    }

    @Test
    fun triggersAreDescribed() {
        fun titles(key: String, config: String) = describeTrigger(key, parse<JsonObject>(config)).map { it.title }
        assertEquals(listOf("Every day at 07:30 UTC", "Every Monday at 07:30 UTC"), titles("interval", """{"cadence":["daily","weekly"],"hour_utc":7,"minute_utc":30}"""))
        assertEquals(listOf("Every Sunday at 00:00 UTC"), titles("interval", """{"cadence":["weekly"],"day_of_week":0}"""))
        val trigger = describeTrigger("issue_labeled", parse<JsonObject>("""{"labels":["bug","crash"],"write_scope":"trigger"}""")).single()
        assertEquals("Issue labeled", trigger.title)
        assertEquals(listOf("Labels: bug, crash"), trigger.conditions)
    }

    @Test
    fun aNewCodespaceOnlySendsWhatWasChosen() {
        assertEquals("{}", NewCodespace(repo).body().toString())
        val codespace = NewCodespace(repo, "main", ".devcontainer/devcontainer.json", "basicLinux32gb", Region.EuropeWest, 30, 7, " Demo ")
        assertEquals(
            """{"ref":"main","devcontainer_path":".devcontainer/devcontainer.json","machine":"basicLinux32gb","geo":"EuropeWest",""" +
                """"idle_timeout_minutes":30,"retention_period_minutes":10080,"display_name":"Demo","multi_repo_permissions_opt_out":true}""",
            codespace.body(withoutPermissions = true).toString(),
        )
    }

    @Test
    fun codespacesKnowWhatCanBeDone() {
        val running = parse<Codespace>(codespaceJson("a", "Available", """"git_status":{"has_uncommitted_changes":true}"""))
        assertTrue(running.canStop && !running.canStart && !running.isChanging)
        assertEquals("Uncommitted changes", running.changes)
        val pending = parse<Codespace>(codespaceJson("a", "Shutdown", """"pending_operation":true"""))
        assertTrue(pending.isChanging && !pending.canStart)
        // States that GitHub adds later must not break the list.
        assertFalse(parse<Codespace>(codespaceJson("a", "SomethingNew")).isChanging)
    }

    @Test
    fun linksBecomeSources() {
        assertEquals(LinkedResource(repo, "repository"), parseResource(" octo-org/octo-repo "))
        assertEquals(LinkedResource(repo, "github_issue", number = 7), parseResource("https://github.com/octo-org/octo-repo/issues/7"))
        assertEquals(LinkedResource(repo, "github_pull_request", number = 8), parseResource("https://github.com/octo-org/octo-repo/pull/8/files"))
        val file = parseResource("https://github.com/octo-org/octo-repo/blob/main/docs/style.md")
        assertEquals("""{"resource_type":"github_file","metadata":{"repository_id":5,"file_path":"docs/style.md"}}""", file?.body(5).toString())
        assertNull(parseResource("https://example.com/octo-org/octo-repo"))
        assertNull(parseResource("hello"))
    }

    @Test
    fun sourcesLeadToTheirScreens() {
        val issue = parse<ResourceResponse>("""{"id":1,"resource_type":"github_issue","metadata":{"repository_id":5,"number":7}}""")
        val known = issue.toResource(repo, SubjectInfo("It crashes", SubjectState.IssueOpen))
        assertEquals("It crashes", known.title)
        assertEquals(Route.Issue(repo, 7), known.route)
        assertNull(issue.toResource(null, null).route)
        val note = parse<ResourceResponse>("""{"id":2,"resource_type":"free_text","metadata":{"name":"Style","text":"Be brief"}}""")
        assertEquals("Be brief", note.toResource(null, null).text)
    }

    @Test
    fun clearedTextsOfASpaceAreSent() {
        assertEquals(
            """{"name":"Docs","description":"","general_instructions":"","base_role":"no_access"}""",
            SpaceDraft("Docs ").body().toString(),
        )
        assertFalse(SpaceDraft("Docs", instructions = "a".repeat(4001)).canSave)
    }

    @Test
    fun savingASpaceKeepsWhatMembersMayDo() {
        val space = parse<Space>("""{"number":1,"name":"Docs","base_role":"writer","updated_at":"2026-01-01T10:00:00Z"}""")
        assertTrue(""""base_role":"writer"""" in space.toDraft().copy(name = "New").body().toString())
    }

    @Test
    fun deletingACodespaceSaysWhatIsLost() {
        fun warning(vararg fields: String) = parse<Codespace>(codespaceJson("demo", "Shutdown", *fields)).deletionWarning
        assertEquals("Changes that were not pushed will be lost.", warning())
        assertTrue("pushed to the repository" in warning(""""git_status":{"has_unpushed_changes":false,"has_uncommitted_changes":false}"""))
        assertTrue("unpushed changes" in warning(""""git_status":{"has_unpushed_changes":true,"has_uncommitted_changes":false}"""))
        assertTrue("never published" in warning(""""repository":null"""))
    }

    @Test
    fun pollingKeepsLaterPages() {
        val key: (String) -> Any = { it.first() }
        assertEquals(listOf("c", "a2", "b"), mergeFirstPage(listOf("a", "b"), Page(listOf("c", "a2"), "2"), key))
        assertEquals(listOf("a2"), mergeFirstPage(listOf("a", "b"), Page(listOf("a2"), null), key))
    }

    @Test
    fun missingScopesAreExplained() {
        val refusal = GitHubException.Forbidden("Must have admin rights to Repository.")
        val scope = assertIs<GitHubException.Forbidden>(Requirement.Codespaces.explain(refusal, setOf("repo")))
        assertEquals(setOf("codespace"), scope.missingScopes)
        val fineGrained = Requirement.Codespaces.explain(refusal, null)
        assertTrue("permission \"Codespaces\"" in fineGrained.message && refusal.message in fineGrained.message)
        val offline = GitHubException.Network(RuntimeException())
        assertEquals(offline, Requirement.Codespaces.explain(offline, setOf("repo")))
    }

    @Test
    fun repositoriesAreFoundByOwnerAndName() {
        assertEquals("octo in:name fork:true", repositorySearch("octo"))
        assertEquals("rep in:name fork:true user:octo-org", repositorySearch("octo-org/rep"))
    }
}

internal fun codespaceJson(name: String, state: String, vararg fields: String): String =
    (
        listOf(
            """"name":"$name"""",
            """"state":"$state"""",
            """"owner":{"login":"octocat"}""",
            """"repository":{"id":5,"full_name":"octo-org/octo-repo"}""",
            """"created_at":"2026-01-01T10:00:00Z"""",
        ) + fields
    ).joinToString(",", "{", "}")
