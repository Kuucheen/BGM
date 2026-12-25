package io.github.kuucheen.bettergithub.feature.issues

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class IssuesScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val react = RepoId("primer", "react")
    private val vscode = RepoId("microsoft", "vscode")
    private val nextJs = RepoId("vercel", "next.js")

    @Test
    fun list() = liveScreenTest(Route.Issues(cli), issuesFeature) {
        waitForContent()
        screenshot("list")
    }

    @Test
    fun filteredList() = liveScreenTest(
        Route.Issues(react, "is:issue state:closed label:react"),
        issuesFeature,
        theme = PrimerThemeName.Light,
    ) {
        waitForContent()
        screenshot("list-filtered")
    }

    @Test
    fun longIssue() = liveScreenTest(Route.Issue(cli, 326), issuesFeature, heightDp = 1500) {
        waitForContent()
        screenshot("issue-long")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Load more"))
        waitForContent()
        screenshot("issue-gap")
    }

    @Test
    fun linkedComment() = liveScreenTest(Route.Issue(cli, 326, commentId = 694676958), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("issue-linked-comment")
    }

    @Test
    fun pinnedIssues() = liveScreenTest(Route.Issues(vscode), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("list-pinned")
        compose.onNodeWithText("Labels").performClick()
        waitForContent()
        screenshot("list-filter")
    }

    @Test
    fun subIssues() = liveScreenTest(Route.Issue(react, 8676), issuesFeature, heightDp = 1800) {
        waitForContent()
        screenshot("issue-sub-issues")
    }

    @Test
    fun blockedIssue() = liveScreenTest(
        Route.Issue(RepoId("microsoft", "arc-switch"), 88),
        issuesFeature,
        theme = PrimerThemeName.Light,
        heightDp = 1800,
    ) {
        waitForContent()
        screenshot("issue-blocked")
    }

    @Test
    fun labels() = liveScreenTest(Route.Labels(vscode), issuesFeature) {
        // The numbers of issues come later.
        waitForContent(settleMillis = 6_000)
        screenshot("labels")
    }

    @Test
    fun milestones() = liveScreenTest(Route.Milestones(RepoId("square", "okio")), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("milestones")
    }

    @Test
    fun milestone() = liveScreenTest(Route.Milestone(vscode, 8), issuesFeature) {
        waitForContent()
        screenshot("milestone")
    }

    @Test
    fun templates() = liveScreenTest(Route.NewIssue(nextJs), issuesFeature) {
        waitForContent()
        screenshot("new-issue-templates")
    }

    @Test
    fun issueForm() = liveScreenTest(Route.NewIssue(nextJs, template = "1.bug_report.yml"), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("new-issue-form")
        compose.onNodeWithText("Title").performTextInput("Crash")
        compose.onNodeWithText("Create").performClick()
        waitForContent()
        compose.onAllNodesWithText("This field is required").onFirst().assertIsDisplayed()
        screenshot("new-issue-form-errors")
    }

    @Test
    fun similarIssues() = liveScreenTest(Route.NewIssue(cli), issuesFeature) {
        waitForContent()
        compose.onNodeWithText("Blank issue").performClick()
        waitForContent()
        compose.onNodeWithText("Title").performTextInput("gh pr create fails behind a proxy")
        waitForContent(settleMillis = 3_000)
        screenshot("new-issue-similar")
    }
}
