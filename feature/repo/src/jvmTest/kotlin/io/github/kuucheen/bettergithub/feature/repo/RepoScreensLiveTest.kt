package io.github.kuucheen.bettergithub.feature.repo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class RepoScreensLiveTest {
    private val cli = RepoId("cli", "cli")

    @Test
    fun largeRepository() = liveScreenTest(Route.Repo(cli), repoFeature, heightDp = 1900) {
        waitForContent()
        screenshot("repo-cli")
    }

    @Test
    fun smallRepository() = liveScreenTest(
        Route.Repo(RepoId("octocat", "Hello-World")),
        repoFeature,
        theme = PrimerThemeName.Light,
        heightDp = 1500,
    ) {
        waitForContent()
        screenshot("repo-small")
    }

    @Test
    fun fork() = liveScreenTest(
        Route.Repo(RepoId("JetBrains", "compose-multiplatform-core")),
        repoFeature,
        theme = PrimerThemeName.Light,
        heightDp = 1500,
    ) {
        waitForContent()
        screenshot("repo-fork")
    }

    @Test
    fun branches() = liveScreenTest(Route.Repo(RepoId("JetBrains", "kotlin")), repoFeature) {
        waitForContent()
        compose.onNodeWithText("master").performClick()
        waitForContent()
        screenshot("branches")
    }

    @Test
    fun contributors() = liveScreenTest(Route.Contributors(RepoId("square", "okio")), repoFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("contributors")
    }

    @Test
    fun activity() = liveScreenTest(Route.Activity(cli), repoFeature) {
        waitForContent()
        screenshot("activity")
    }

    @Test
    fun wiki() = liveScreenTest(Route.Wiki(RepoId("ocornut", "imgui")), repoFeature) {
        waitForContent()
        screenshot("wiki")
    }

    @Test
    fun newRepository() = liveScreenTest(Route.NewRepo, repoFeature, theme = PrimerThemeName.Light, heightDp = 1300) {
        waitForContent()
        screenshot("new-repo")
    }

    @Test
    fun newFork() = liveScreenTest(Route.Fork(cli), repoFeature) {
        waitForContent()
        screenshot("fork")
    }
}
