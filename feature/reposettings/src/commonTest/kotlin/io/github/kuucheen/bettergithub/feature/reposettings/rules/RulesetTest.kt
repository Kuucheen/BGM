package io.github.kuucheen.bettergithub.feature.reposettings.rules

import io.github.kuucheen.bettergithub.feature.reposettings.FakeGitHub
import io.github.kuucheen.bettergithub.feature.reposettings.ModelTest
import io.github.kuucheen.bettergithub.feature.reposettings.json
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** The parts of a ruleset that are sent back, including ones the app doesn't know. */
private const val CONTENT = """"name":"Main","target":"branch",
    "bypass_actors":[{"actor_id":5,"actor_type":"RepositoryRole","bypass_mode":"pull_request"},{"actor_type":"DeployKey","bypass_mode":"always"}],
    "conditions":{"ref_name":{"include":["~DEFAULT_BRANCH"],"exclude":[]},"future":{"a":1}},
    "rules":[{"type":"deletion"},{"type":"commit_message_pattern","parameters":{"operator":"contains","pattern":"JIRA"}},
        {"type":"pull_request","parameters":{"required_approving_review_count":1,"require_extra_approval_for_unattributed_changes":true}},
        {"type":"required_status_checks","parameters":{"required_status_checks":[{"context":"build","integration_id":15368}],
            "strict_required_status_checks_policy":true}}]"""

private const val RULESET = """{"id":7,"source_type":"Repository","source":"octo/hello","enforcement":"active",$CONTENT}"""
private const val LIST = """[{"id":7,"name":"Main","target":"branch","source_type":"Repository","source":"octo/hello","enforcement":"active"}]"""

@OptIn(ExperimentalCoroutinesApi::class)
class RulesetTest : ModelTest() {
    private val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/rulesets" to LIST, "/repos/octo/hello/rulesets/7" to RULESET))

    private suspend fun ruleset(): Ruleset = fake.client.get("/repos/octo/hello/rulesets/7")

    @Test
    fun disablingKeepsEverythingElse() = runTest(scheduler) {
        val model = RulesetsModel(repo, fake.client)
        model.setEnforcement(model.rulesets.loaded().single(), Enforcement.Disabled)
        advanceUntilIdle()
        val change = fake.changes.single()
        assertEquals("PUT" to "/repos/octo/hello/rulesets/7", change.method to change.path)
        assertEquals(json("""{"enforcement":"disabled",$CONTENT}"""), change.body)
        assertEquals("disabled", model.rulesets.loaded().single().enforcement)
    }

    @Test
    fun aRefusedChangeIsUndone() = runTest(scheduler) {
        fake.changeStatus = HttpStatusCode.Forbidden
        val model = RulesetsModel(repo, fake.client)
        model.delete(model.rulesets.loaded().single())
        assertEquals(emptyList(), model.rulesets.loaded())
        advanceUntilIdle()
        assertEquals("Main", model.rulesets.loaded().single().name)
    }

    @Test
    fun changingAnOptionKeepsTheUnknownOnes() = runTest(scheduler) {
        val changed = ruleset().withParameter(RuleType.PullRequest, "required_approving_review_count", 2)
        val rules = changed.toBody().getValue("rules").jsonArray
        assertEquals(
            json("""{"type":"pull_request","parameters":{"required_approving_review_count":2,"require_extra_approval_for_unattributed_changes":true}}"""),
            rules[2],
        )
        assertEquals(4, rules.size)
    }

    @Test
    fun checksStayTiedToTheirApps() = runTest(scheduler) {
        val ruleset = ruleset()
        val checks = requiredChecks(ruleset.rule(RuleType.StatusChecks)?.parameters!!)
        val parameters = ruleset.withChecks(checks + RequiredCheck("lint", null)).rule(RuleType.StatusChecks)?.parameters!!
        assertEquals(json("""[{"context":"build","integration_id":15368},{"context":"lint"}]"""), parameters["required_status_checks"])
        assertEquals(json("true"), parameters["strict_required_status_checks_policy"])
    }

    @Test
    fun targetsAreFullReferences() = runTest(scheduler) {
        assertEquals("refs/heads/release/*", RulesetTarget.Branch.toRef("release/*"))
        assertEquals("refs/tags/v*", RulesetTarget.Tag.toRef("v*"))
        assertEquals("~ALL", RulesetTarget.Branch.toRef("~ALL"))
        assertEquals("refs/heads/main", RulesetTarget.Branch.toRef("refs/heads/main"))
        assertEquals("release/*", RulesetTarget.Branch.refTitle("refs/heads/release/*"))

        val conditions = ruleset().withRefs(excluded = listOf("refs/heads/old")).toBody().getValue("conditions").jsonObject
        assertEquals(json("""{"ref_name":{"include":["~DEFAULT_BRANCH"],"exclude":["refs/heads/old"]},"future":{"a":1}}"""), conditions)
    }

    @Test
    fun hiddenBypassListsAreNotEmptied() {
        assertEquals(null, Ruleset(name = "A", bypassActors = null).toBody()["bypass_actors"])
        assertEquals(json("[]"), Ruleset(name = "A", bypassActors = emptyList()).toBody()["bypass_actors"])
    }

    @Test
    fun saysWhatIsMissing() {
        val new = Ruleset.new(RulesetTarget.Branch).copy(name = "Main")
        assertNull(new.problem)
        assertNotNull(new.copy(name = " ").problem)
        assertNotNull(new.toggle(RuleType.StatusChecks, true).problem)
        assertNotNull(new.toggle(RuleType.Deployments, true).problem)
        assertNull(new.toggle(RuleType.StatusChecks, true).withChecks(listOf(RequiredCheck("build", null))).problem)
        val push = Ruleset.new(RulesetTarget.Push).copy(name = "Files").toggle(RuleType.FileExtensions, true)
        assertNotNull(push.problem)
        assertNull(push.withParameter(RuleType.FileExtensions, "restricted_file_extensions", listOf("*.jar")).problem)
        assertEquals(null, push.toBody()["conditions"] as? JsonObject)
    }
}
