package io.github.kuucheen.bettergithub.feature.reposettings.branches

import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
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

private const val NO_ACTORS = """{"totalCount":0,"nodes":[]}"""

private fun rule(pushAllowances: String = NO_ACTORS) = """{"data":{"node":{"__typename":"BranchProtectionRule","id":"BPR_1","pattern":"main",
    "requiresApprovingReviews":true,"requiredApprovingReviewCount":2,"dismissesStaleReviews":true,"requiresCodeOwnerReviews":true,
    "requireLastPushApproval":true,"restrictsReviewDismissals":false,"reviewDismissalAllowances":$NO_ACTORS,
    "bypassPullRequestAllowances":{"totalCount":1,"nodes":[{"actor":{"__typename":"App","id":"A_1","databaseId":7,"slug":"bot","name":"Bot","logoUrl":""}}]},
    "requiresStatusChecks":true,"requiresStrictStatusChecks":false,
    "requiredStatusChecks":[{"context":"build","app":{"__typename":"App","id":"A_2","databaseId":15368,"slug":"actions","name":"Actions","logoUrl":""}},
        {"context":"lint","app":null}],
    "requiresConversationResolution":true,"requiresCommitSignatures":true,"requiresLinearHistory":true,"requiresDeployments":true,
    "requiredDeploymentEnvironments":["staging"], "lockBranch":true, "lockAllowsFetchAndMerge":true, "isAdminEnforced":true,
    "restrictsPushes":true,
    "blocksCreations":true,"pushAllowances":$pushAllowances,"allowsForcePushes":false,
    "bypassForcePushAllowances":{"totalCount":1,"nodes":[{"actor":{"__typename":"User","id":"U_1","databaseId":1,"login":"mona","fullName":null,"avatarUrl":""}}]},
    "allowsDeletions":true}}}"""

@OptIn(ExperimentalCoroutinesApi::class)
class ProtectionRuleTest : ModelTest() {
    private suspend fun edit(answer: String, change: ProtectionRule.() -> ProtectionRule): Pair<ProtectionRuleModel, FakeGitHub> {
        val fake = FakeGitHub(scheduler, mapOf("ProtectionRule" to answer))
        val model = ProtectionRuleModel(repo, "BPR_1", fake.client)
        model.form.loaded()
        model.edit(change)
        return model to fake
    }

    @Test
    fun changingOneOptionSendsAllOthersToo() = runTest(scheduler) {
        val (model, fake) = edit(rule()) { copy(approvals = 3) }
        model.save(model.form.loaded().draft)
        advanceUntilIdle()

        val expected = json(
            """{"branchProtectionRuleId":"BPR_1","pattern":"main","requiresApprovingReviews":true,"requiredApprovingReviewCount":3,
            "dismissesStaleReviews":true,"requiresCodeOwnerReviews":true,"requireLastPushApproval":true,"restrictsReviewDismissals":false,
            "bypassPullRequestActorIds":["A_1"],"requiresStatusChecks":true,"requiresStrictStatusChecks":false,
            "requiredStatusChecks":[{"appId":"A_2","context":"build"},{"appId":"any","context":"lint"}],
            "requiresConversationResolution":true,
            "requiresCommitSignatures":true, "requiresLinearHistory":true, "requiresDeployments":true,
            "requiredDeploymentEnvironments":["staging"],
            "lockBranch":true, "lockAllowsFetchAndMerge":true, "isAdminEnforced":true, "restrictsPushes":true, "blocksCreations":true,
            "pushActorIds":[],
            "allowsForcePushes":false,"bypassForcePushActorIds":["U_1"],"allowsDeletions":true}""",
        )
        assertEquals("UpdateProtectionRule", fake.changes.single().path)
        assertEquals(expected, fake.changes.single().body)
        assertTrue(model.done.value)
    }

    @Test
    fun aRuleWithHiddenActorsCantBeSaved() = runTest(scheduler) {
        val (model, _) = edit(rule(pushAllowances = """{"totalCount":2,"nodes":[{"actor":null},{"actor":null}]}""")) { copy(approvals = 3) }
        val draft = model.form.loaded().draft
        assertFalse(draft.isComplete)
        assertNotNull(draft.problem)
    }

    @Test
    fun optionsOfSwitchesThatAreOffAreNotSent() {
        val someone = Actor(ActorKind.Team, "T_1", 1, "team", "Team", null)
        val input = ProtectionRule("release/*", pushers = listOf(someone), checks = listOf(StatusCheck("build"))).toCreateInput("R_1")
        assertNull(input.pushActorIds.getOrNull())
        assertNull(input.requiredStatusChecks.getOrNull())
        assertEquals(false, input.restrictsPushes.getOrNull())
        assertEquals("R_1", input.repositoryId)
    }

    @Test
    fun everyoneMayForcePushOnlyIfSaid() {
        val someone = Actor(ActorKind.Person, "U_1", 1, "mona", "Mona", null)
        val named = ProtectionRule("main", namedForcePushers = listOf(someone))
        assertEquals(emptyList(), named.toUpdateInput("").bypassForcePushActorIds.getOrNull())
        val specific = named.copy(forcePushers = ForcePushers.Specific).toUpdateInput("")
        assertEquals(false to listOf("U_1"), specific.allowsForcePushes.getOrNull() to specific.bypassForcePushActorIds.getOrNull())
        assertEquals(true, named.copy(forcePushers = ForcePushers.Everyone).toUpdateInput("").allowsForcePushes.getOrNull())
    }

    @Test
    fun saysWhatIsMissing() {
        assertNotNull(ProtectionRule().problem)
        assertNotNull(ProtectionRule("main", requiresChecks = true).problem)
        assertNotNull(ProtectionRule("main", requiresDeployments = true).problem)
        assertNull(ProtectionRule("main").problem)
    }
}
