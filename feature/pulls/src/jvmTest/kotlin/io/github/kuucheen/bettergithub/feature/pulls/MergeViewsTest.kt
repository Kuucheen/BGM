package io.github.kuucheen.bettergithub.feature.pulls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.pulls.checks.Check
import io.github.kuucheen.bettergithub.feature.pulls.checks.CheckGroupKey
import io.github.kuucheen.bettergithub.feature.pulls.merge.BranchRules
import io.github.kuucheen.bettergithub.feature.pulls.merge.CommitText
import io.github.kuucheen.bettergithub.feature.pulls.merge.HeadBranch
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeModel
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergePermissions
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeSections
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeStatus
import io.github.kuucheen.bettergithub.feature.pulls.merge.ReviewStatus
import kotlin.test.Test
import org.koin.compose.koinInject
import org.koin.dsl.module

/** What only people with write access see, for which there is no public example. */
@OptIn(ExperimentalTestApi::class)
class MergeViewsTest {
    private val pull = SubjectRef("PR_1", RepoId("octo", "repo"), 12, SubjectKind.PullRequest)

    private val ready = MergeStatus(
        pullId = pull.id,
        state = SubjectState.PullOpen,
        headSha = "abc",
        baseBranch = "main",
        head = HeadBranch("topic", pull.repo, "R_1", "REF_1", canDelete = true, canPush = true),
        mergeable = MergeableState.MERGEABLE,
        mergeState = MergeStateStatus.CLEAN,
        reviews = ReviewStatus(PullRequestReviewDecision.APPROVED, approvedBy = listOf("hubot")),
        unresolvedConversations = 0,
        rules = BranchRules(approvals = 1),
        permissions = MergePermissions(canMerge = true, canUpdate = true, canUpdateBranch = true, canBypass = true),
        methods = listOf(PullRequestMergeMethod.SQUASH, PullRequestMergeMethod.MERGE, PullRequestMergeMethod.REBASE),
        messages = mapOf(PullRequestMergeMethod.SQUASH to CommitText("Fix the login (#12)", "* Fix the login\n\n* Add a test")),
        commitEmails = listOf("octocat@github.com", "octocat@users.noreply.github.com"),
    )

    private val blocked = ready.copy(
        mergeState = MergeStateStatus.BLOCKED,
        reviews = ReviewStatus(PullRequestReviewDecision.REVIEW_REQUIRED),
    )

    private fun check(name: String, state: CheckState) = Check(name, name, state, null, isRequired = true, group = CheckGroupKey("CI"))

    private val checks = listOf(check("build", CheckState.Success), check("test", CheckState.Failure))

    private fun show(theme: PrimerThemeName, name: String, act: ScreenTestScope.() -> Unit) {
        val boxes = Feature(module { }) {
            entry<Route.Pull> {
                val github = koinInject<GitHubClient>()
                val model = remember { MergeModel(pull.repo, pull.number, github) }
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(16.dp)) {
                    MergeSections(pull, ready, checks.take(1), model, onOpenChecks = {})
                    MergeSections(pull, blocked, checks, model, onOpenChecks = {})
                }
            }
        }
        screenTest(Route.Pull(pull.repo, pull.number), boxes, theme = theme, heightDp = 1200) {
            waitForContent(settleMillis = 300)
            act()
            screenshot(name)
        }
    }

    @Test
    fun boxes() = show(PrimerThemeName.Light, "merge-boxes") {
        compose.onNodeWithText("Merge without waiting for requirements").assertExists()
    }

    @Test
    fun sheet() = show(PrimerThemeName.Dark, "merge-sheet") {
        compose.onAllNodesWithText("Squash and merge")[0].performClick()
        waitForContent(settleMillis = 500)
        compose.onNodeWithText("Confirm squash and merge").assertExists()
    }
}
