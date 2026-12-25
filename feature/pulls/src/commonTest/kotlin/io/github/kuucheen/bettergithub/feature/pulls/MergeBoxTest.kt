package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.feature.pulls.checks.Check
import io.github.kuucheen.bettergithub.feature.pulls.checks.CheckGroupKey
import io.github.kuucheen.bettergithub.feature.pulls.merge.AutoMerge
import io.github.kuucheen.bettergithub.feature.pulls.merge.BranchRules
import io.github.kuucheen.bettergithub.feature.pulls.merge.HeadBranch
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeAction
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeBox
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergePermissions
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeQueue
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeStatus
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeTone
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeTopic
import io.github.kuucheen.bettergithub.feature.pulls.merge.ReviewStatus
import io.github.kuucheen.bettergithub.feature.pulls.merge.RuleResponse
import io.github.kuucheen.bettergithub.feature.pulls.merge.mergeBox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.fold

class MergeBoxTest {
    private val maintainer = MergePermissions(canMerge = true, canUpdate = true, canDisableAutoMerge = true)

    private val ready = MergeStatus(
        pullId = "PR_1",
        state = SubjectState.PullOpen,
        headSha = "abc",
        baseBranch = "main",
        head = HeadBranch("topic", RepoId("octo", "repo"), "R_1", "REF_1", canDelete = true, canPush = true),
        mergeable = MergeableState.MERGEABLE,
        mergeState = MergeStateStatus.CLEAN,
        reviews = ReviewStatus(decision = null),
        unresolvedConversations = 0,
        rules = BranchRules(),
        permissions = maintainer,
        methods = listOf(PullRequestMergeMethod.SQUASH),
    )

    private val approved = ReviewStatus(PullRequestReviewDecision.APPROVED, approvedBy = listOf("hubot"))

    private fun check(name: String, state: CheckState, required: Boolean = false) =
        Check(name, name, state, null, required, CheckGroupKey("CI"))

    private fun MergeBox.section(topic: MergeTopic) = sections.singleOrNull { it.topic == topic }

    @Test
    fun cleanPullRequestCanBeMerged() {
        val box = ready.copy(reviews = approved).mergeBox(listOf(check("build", CheckState.Success), check("docs", CheckState.Skipped)))

        assertEquals(MergeAction.Merge, box.action)
        assertEquals(MergeTone.Success, box.tone)
        assertEquals(listOf(MergeTopic.Reviews, MergeTopic.Checks, MergeTopic.Mergeability), box.sections.map { it.topic })
        assertEquals("1 approving review by reviewers with write access.", box.section(MergeTopic.Reviews)?.description)
        assertEquals("1 skipped, 1 successful check", box.section(MergeTopic.Checks)?.description)
    }

    @Test
    fun optionalFailuresDoNotPreventMerging() {
        val box = ready.copy(mergeState = MergeStateStatus.UNSTABLE)
            .mergeBox(listOf(check("flaky", CheckState.Failure), check("build", CheckState.Success)))

        assertEquals(MergeAction.Merge, box.action)
        assertEquals("Some checks were not successful", box.section(MergeTopic.Checks)?.title)
    }

    @Test
    fun missingApprovalsAreCounted() {
        val status = ready.copy(
            mergeState = MergeStateStatus.BLOCKED,
            rules = BranchRules(approvals = 2),
            reviews = ReviewStatus(PullRequestReviewDecision.REVIEW_REQUIRED, approvedBy = listOf("hubot")),
        )

        val box = status.mergeBox(emptyList())

        assertEquals(MergeAction.Blocked, box.action)
        assertEquals(
            "At least 2 approving reviews are required by reviewers with write access. So far there is 1.",
            box.section(MergeTopic.Reviews)?.description,
        )
        // The review explains why merging is blocked, so the branch itself is fine.
        assertEquals("No conflicts with base branch", box.section(MergeTopic.Mergeability)?.title)
    }

    @Test
    fun namesTheCodeOwnersThatAreMissing() {
        val status = ready.copy(
            mergeState = MergeStateStatus.BLOCKED,
            rules = BranchRules(approvals = 1, codeOwners = true),
            reviews = ReviewStatus(
                PullRequestReviewDecision.REVIEW_REQUIRED,
                approvedBy = listOf("hubot"),
                awaiting = listOf("monalisa", "design"),
                awaitingCodeOwners = listOf("design"),
            ),
        )

        assertEquals("Code owner review required by design.", status.mergeBox(null).section(MergeTopic.Reviews)?.description)
    }

    @Test
    fun requestedChangesBlock() {
        val status = ready.copy(
            mergeState = MergeStateStatus.BLOCKED,
            reviews = ReviewStatus(PullRequestReviewDecision.CHANGES_REQUESTED, changesRequestedBy = listOf("hubot", "monalisa")),
        )

        val section = status.mergeBox(null).section(MergeTopic.Reviews)

        assertEquals("Changes requested", section?.title)
        assertEquals("2 reviews requesting changes by reviewers with write access.", section?.description)
        assertEquals(MergeTone.Blocking, section?.tone)
    }

    @Test
    fun requiredChecksThatNeverStartedAreExpected() {
        val status = ready.copy(mergeState = MergeStateStatus.BLOCKED, rules = BranchRules(checks = setOf("build", "lint")))

        val section = status.mergeBox(listOf(check("build", CheckState.Success, required = true))).section(MergeTopic.Checks)

        assertEquals("Some checks haven't completed yet", section?.title)
        assertEquals("1 queued, 1 successful check", section?.description)
        assertEquals(MergeTone.Pending, section?.tone)
    }

    @Test
    fun conversationsOnlyMatterWhenTheRulesSaySo() {
        val open = ready.copy(unresolvedConversations = 2)

        assertNull(open.mergeBox(null).section(MergeTopic.Conversations))
        assertEquals(
            "2 conversations must be resolved before merging.",
            open.copy(rules = BranchRules(resolvedConversations = true)).mergeBox(null).section(MergeTopic.Conversations)?.description,
        )
    }

    @Test
    fun conflictsBlockMerging() {
        val box = ready.copy(mergeable = MergeableState.CONFLICTING, mergeState = MergeStateStatus.DIRTY).mergeBox(null)

        assertEquals(MergeAction.Blocked, box.action)
        assertEquals("This branch has conflicts that must be resolved", box.section(MergeTopic.Conflicts)?.title)
        assertFalse(box.canBypass)
    }

    @Test
    fun outdatedBranchesOnlyBlockWhenTheyMustBeCurrent() {
        val permissions = maintainer.copy(canUpdateBranch = true)
        val optional = ready.copy(permissions = permissions).mergeBox(null)
        val required = ready.copy(permissions = permissions, mergeState = MergeStateStatus.BEHIND).mergeBox(null)

        assertEquals(MergeTone.Neutral, optional.section(MergeTopic.Outdated)?.tone)
        assertEquals(MergeAction.Merge, optional.action)
        assertEquals(MergeTone.Blocking, required.section(MergeTopic.Outdated)?.tone)
        assertEquals(MergeAction.Blocked, required.action)
    }

    @Test
    fun unexplainedBlockNamesTheRules() {
        val status = ready.copy(mergeState = MergeStateStatus.BLOCKED, rules = BranchRules(signedCommits = true, linearHistory = true))

        val section = status.mergeBox(emptyList()).section(MergeTopic.Requirements)

        assertEquals(
            "The rules of main require that commits must have verified signatures and the history must be linear.",
            section?.description,
        )
    }

    @Test
    fun draftsHaveToBeMarkedAsReady() {
        val draft = ready.copy(state = SubjectState.PullDraft, mergeState = MergeStateStatus.BLOCKED)

        assertEquals(MergeAction.ReadyForReview, draft.mergeBox(null).action)
        assertEquals(MergeTone.Neutral, draft.mergeBox(null).tone)
        assertNull(draft.copy(permissions = MergePermissions(canMerge = false, canUpdate = false)).mergeBox(null).action)
    }

    @Test
    fun autoMergeIsOfferedWhileRequirementsAreMissing() {
        val status = ready.copy(mergeState = MergeStateStatus.BLOCKED, permissions = maintainer.copy(canEnableAutoMerge = true))
        val enabled = status.copy(autoMerge = AutoMerge(PullRequestMergeMethod.SQUASH, "monalisa"))

        assertEquals(MergeAction.EnableAutoMerge, status.mergeBox(null).action)
        assertEquals(MergeAction.DisableAutoMerge, enabled.mergeBox(null).action)
        assertTrue("monalisa" in enabled.mergeBox(null).section(MergeTopic.AutoMerge)!!.description)
    }

    @Test
    fun mergeQueueReplacesTheMergeButton() {
        val queue = MergeQueue("https://github.com/octo/repo/queue/main", PullRequestMergeMethod.SQUASH)
        val queued = queue.copy(position = 2, secondsToMerge = 600)

        assertEquals(MergeAction.MergeWhenReady, ready.copy(queue = queue, mergeState = MergeStateStatus.BLOCKED).mergeBox(null).action)
        val box = ready.copy(queue = queued, state = SubjectState.PullQueued).mergeBox(null)
        assertEquals(MergeAction.LeaveQueue, box.action)
        assertEquals(
            "This pull request is #2 in the merge queue. It should be merged in about 10 minutes.",
            box.section(MergeTopic.Queue)?.description,
        )
    }

    @Test
    fun adminsMayBypassMissingRequirementsButNotConflicts() {
        val admin = ready.copy(permissions = maintainer.copy(canBypass = true), mergeState = MergeStateStatus.BLOCKED)

        assertTrue(admin.mergeBox(null).canBypass)
        assertFalse(admin.copy(mergeState = MergeStateStatus.CLEAN).mergeBox(null).canBypass)
        assertFalse(admin.copy(mergeable = MergeableState.CONFLICTING).mergeBox(null).canBypass)
    }

    @Test
    fun visitorsSeeTheStateWithoutButtons() {
        val box = ready.copy(permissions = MergePermissions(canMerge = false, canUpdate = false)).mergeBox(null)

        assertNull(box.action)
        assertEquals("No conflicts with base branch", box.section(MergeTopic.Mergeability)?.title)
    }

    @Test
    fun combinesAllRulesOfABranch() {
        val response = """[
            {"type": "deletion"},
            {"type": "pull_request", "parameters": {"required_approving_review_count": 1, "allowed_merge_methods": ["squash", "merge"]}},
            {"type": "pull_request", "parameters": {"required_approving_review_count": 2, "require_code_owner_review": true, "allowed_merge_methods": ["squash"]}},
            {"type": "required_status_checks", "parameters": {"strict_required_status_checks_policy": true, "required_status_checks": [{"context": "lint", "integration_id": 1}]}}
        ]"""

        val rules = GitHubClient.json.decodeFromString<List<RuleResponse>>(response)
            .fold(BranchRules()) { all, rule -> all + rule.toRules() }

        assertEquals(
            BranchRules(
                approvals = 2,
                codeOwners = true,
                checks = setOf("lint"),
                upToDate = true,
                mergeMethods = setOf(PullRequestMergeMethod.SQUASH),
            ),
            rules,
        )
    }
}
