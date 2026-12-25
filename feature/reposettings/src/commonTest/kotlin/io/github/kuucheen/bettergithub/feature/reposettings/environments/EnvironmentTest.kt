package io.github.kuucheen.bettergithub.feature.reposettings.environments

import io.github.kuucheen.bettergithub.feature.reposettings.FakeGitHub
import io.github.kuucheen.bettergithub.feature.reposettings.ModelTest
import io.github.kuucheen.bettergithub.feature.reposettings.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val PRODUCTION = """{"name":"production","can_admins_bypass":false,"protection_rules":[{"type":"wait_timer","wait_timer":30},
    {"type":"required_reviewers","prevent_self_review":true,"reviewers":[{"type":"Team","reviewer":{"id":3,"node_id":"T_3","name":"Ops","slug":"ops"}},
        {"type":"User","reviewer":{"id":1,"node_id":"U_1","login":"mona","avatar_url":""}}]},{"type":"branch_policy"}],
    "deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}"""

@OptIn(ExperimentalCoroutinesApi::class)
class EnvironmentTest : ModelTest() {
    private val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/environments/production" to PRODUCTION))

    @Test
    fun changingOneRuleKeepsTheOthers() = runTest(scheduler) {
        val model = EnvironmentModel(repo, "production", fake.client)
        model.rules.loaded()
        model.change { copy(waitMinutes = 0) }
        advanceUntilIdle()
        assertEquals(
            json(
                """{"wait_timer":0,"prevent_self_review":true,"reviewers":[{"type":"Team","id":3},{"type":"User","id":1}],"can_admins_bypass":false,
                "deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}""",
            ),
            fake.changes.single().body,
        )
    }

    @Test
    fun whatGitHubDoesNotTellIsNotSent() {
        assertFalse("can_admins_bypass" in EnvironmentRules("test").toBody())
    }

    @Test
    fun askedBeforeAnEnvironmentGetsLessSafe() {
        val strict = EnvironmentRules("test", 30, preventsSelfReview = true, adminsCanBypass = false, refs = DeployableRefs.Protected)
        assertNull(strict.weakening(strict.copy(waitMinutes = 60)))
        assertNotNull(strict.weakening(strict.copy(waitMinutes = 0)))
        assertNotNull(strict.weakening(strict.copy(preventsSelfReview = false)))
        assertNotNull(strict.weakening(strict.copy(adminsCanBypass = true)))
        assertNotNull(strict.weakening(strict.copy(refs = DeployableRefs.All)))
        assertFalse(strict.wereSavedAs(strict.copy(adminsCanBypass = true)))
        assertTrue(strict.wereSavedAs(strict.copy(preventsSelfReview = false)))
    }

    @Test
    fun noRestrictionIsSentAsNull() {
        assertEquals(json("null"), EnvironmentRules("test").toBody()["deployment_branch_policy"])
    }

    @Test
    fun neverResetsAnExistingEnvironment() = runTest(scheduler) {
        var created = false
        val model = EnvironmentsModel(repo, fake.client)
        model.create("production") { created = true }
        advanceUntilIdle()
        assertFalse(created)
        assertTrue(fake.changes.isEmpty())

        model.create("a/b") { created = true }
        advanceUntilIdle()
        assertTrue(created)
        assertEquals("/repos/octo/hello/environments/a%2Fb", fake.changes.single().path)
    }
}
