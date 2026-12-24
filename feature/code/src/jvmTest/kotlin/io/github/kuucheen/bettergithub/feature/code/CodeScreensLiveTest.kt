package io.github.kuucheen.bettergithub.feature.code

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class CodeScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val kotlin = RepoId("JetBrains", "kotlin")

    private fun show(name: String, route: Route, theme: PrimerThemeName = PrimerThemeName.Dark) = liveScreenTest(route, codeFeature, theme = theme) {
        waitForContent()
        screenshot(name)
    }

    @Test
    fun tree() = show("tree", Route.Tree(cli, "trunk", "docs"))

    @Test
    fun largeTree() = show("tree-large", Route.Tree(kotlin), PrimerThemeName.Light)

    @Test
    fun source() = show("file-source", Route.File(cli, "trunk", "cmd/gh/main.go", 5, 9))

    @Test
    fun markdown() = show("file-markdown", Route.File(cli, "trunk", "README.md"), PrimerThemeName.Light)

    @Test
    fun commits() = show("commits", Route.Commits(cli, "trunk"))

    @Test
    fun commit() = show("commit", Route.Commit(cli, "0c8853fe5d5b5ec65e967daaf026b1f8ea130771"), PrimerThemeName.Light)

    @Test
    fun findFile() = show("find-file", Route.FindFile(cli))

    @Test
    fun branches() = show("branches", Route.Branches(RepoId("square", "okio")))

    @Test
    fun compare() = show("compare", Route.Compare(cli, "v2.60.0", "v2.61.0"), PrimerThemeName.Light)

    @Test
    fun blame() = liveScreenTest(Route.Blame(cli, "trunk", "cmd/gh/main.go"), codeFeature) {
        waitForContent()
        screenshot("blame")
        compose.onNodeWithText("7").performClick()
        waitForContent()
        screenshot("blame-lines")
    }

    @Test
    fun edit() = liveScreenTest(Route.EditFile(cli, "trunk", "cmd/gh/main.go"), codeFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        compose.onNodeWithText("{").performClick()
        waitForContent()
        screenshot("edit")
        compose.onNodeWithText("Changes").performClick()
        waitForContent()
        screenshot("edit-changes")
        compose.onNodeWithText("Commit changes…").performClick()
        waitForContent()
        screenshot("edit-commit")
    }

    @Test
    fun searchInFile() = liveScreenTest(Route.File(cli, "trunk", "internal/ghcmd/cmd.go"), codeFeature) {
        waitForContent()
        compose.onNodeWithContentDescription("Find in file").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("telemetry")
        waitForContent()
        screenshot("file-find")
        compose.onNodeWithContentDescription("Close search").performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        waitForContent()
        screenshot("file-menu")
        compose.onNodeWithText("Symbols").performClick()
        waitForContent()
        screenshot("file-symbols")
    }

    @Test
    fun fuzzySearch() = liveScreenTest(Route.FindFile(cli), codeFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        compose.onNode(hasSetTextAction()).performTextInput("prmerge")
        waitForContent()
        screenshot("find-file-results")
    }

    @Test
    fun switchBranch() = liveScreenTest(Route.Tree(kotlin, "master", "docs"), codeFeature) {
        waitForContent()
        compose.onNodeWithText("master").performClick()
        waitForContent()
        screenshot("branch-picker")
    }

    @Test
    fun table() = show("file-table", Route.File(RepoId("plotly", "datasets"), null, "2010_alcohol_consumption_by_country.csv"))

    @Test
    fun notebook() = show("file-notebook", Route.File(RepoId("jupyter", "notebook"), null, "docs/source/examples/Notebook/Running Code.ipynb"), PrimerThemeName.Light)

    @Test
    fun image() = liveScreenTest(Route.File(cli, "trunk", "docs/primer/foundations/images/Colors.png"), codeFeature) {
        waitForContent(settleMillis = 4_000)
        screenshot("file-image")
    }

    @Test
    fun readme() = liveScreenTest(Route.Tree(RepoId("square", "okio"), null, "okio-testing-support"), codeFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("tree-small")
    }

    @Test
    fun commitChecks() = liveScreenTest(Route.Commit(cli, "0c8853fe5d5b5ec65e967daaf026b1f8ea130771"), codeFeature) {
        waitForContent()
        compose.onNodeWithText("All checks have passed").performClick()
        waitForContent()
        screenshot("commit-checks")
    }

    @Test
    fun newFile() = liveScreenTest(Route.EditFile(cli, "trunk", "docs", isNew = true), codeFeature) {
        waitForContent()
        screenshot("edit-new")
    }

    @Test
    fun missingFile() = show("file-missing", Route.File(cli, "trunk", "nothing/here.txt"), PrimerThemeName.Light)
}
