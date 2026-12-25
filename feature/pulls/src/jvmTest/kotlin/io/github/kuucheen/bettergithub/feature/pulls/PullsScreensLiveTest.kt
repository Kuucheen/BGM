package io.github.kuucheen.bettergithub.feature.pulls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.PullTab
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PullsScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val react = RepoId("primer", "react")

    private fun show(route: Route, name: String, light: Boolean = false, heightDp: Int = 891) = liveScreenTest(
        route,
        pullsFeature,
        theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark,
        heightDp = heightDp,
    ) {
        waitForContent()
        screenshot(name)
    }

    @Test
    fun list() = show(Route.Pulls(react), "list")

    @Test
    fun reviewedPull() = show(Route.Pull(cli, 15252), "pull-reviewed", heightDp = 3600)

    @Test
    fun mergeBox() = liveScreenTest(Route.Pull(cli, 15252), pullsFeature, heightDp = 1600) {
        waitForContent()
        compose.onNodeWithText("Ready to merge").performClick()
        waitForContent()
        screenshot("pull-merge-box")
    }

    @Test
    fun mergedPull() = show(Route.Pull(RepoId("square", "okio"), 1500), "pull-merged", light = true, heightDp = 1800)

    @Test
    fun commits() = show(Route.Pull(react, 9208, PullTab.Commits), "commits", light = true)

    @Test
    fun checks() = show(Route.Pull(react, 9208, PullTab.Checks), "checks")

    @Test
    fun files() = show(Route.Pull(cli, 15252, PullTab.Files), "files", heightDp = 1600)

    @Test
    fun threadOpensInDiff() = liveScreenTest(Route.Pull(cli, 15252), pullsFeature) {
        waitForContent()
        compose.onNodeWithText("Ready to merge").performClick()
        waitForContent()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(showsInDiff)
        compose.onAllNodes(showsInDiff).onFirst().performClick()
        waitForContent()
        screenshot("files-opened-thread")
    }

    private val showsInDiff = SemanticsMatcher("opens the diff") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show in diff" }

    @Test
    fun writeReview() = liveScreenTest(Route.Pull(cli, 15252, PullTab.Files), pullsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        compose.onNodeWithContentDescription("Show file tree").performClick()
        waitForContent()
        screenshot("file-tree")
        compose.onAllNodesWithText("client.go").onFirst().performClick()
        waitForContent()
        compose.onNodeWithText("305").performClick()
        waitForContent()
        compose.onNodeWithText("Comment on line R305").assertExists()
        screenshot("comment-sheet")
        compose.onNodeWithText("Cancel").performClick()
        waitForContent()
        compose.onNodeWithText("Review changes").performClick()
        waitForContent()
        screenshot("finish-review")
    }

    @Test
    fun manyFiles() = show(Route.Pull(react, 9208, PullTab.Files), "files-many", light = true)

    @Test
    fun newPull() = show(Route.NewPull(cli, "trunk", "bagtoad/ma-03-identity-store"), "new-pull", light = true, heightDp = 1500)

    @Test
    fun newPullWithoutBranch() = show(Route.NewPull(cli), "new-pull-empty")

    @Test
    fun missingPull() = show(Route.Pull(cli, 99_999_999), "pull-missing")
}
