package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class GistScreensLiveTest {
    private fun ScreenTestScope.tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
        waitForContent()
    }

    @Test
    fun gistsOfSomebody() = liveScreenTest(Route.Gists("paulirish"), gistsFeature) {
        waitForContent()
        screenshot("gists")
    }

    @Test
    fun discover() = liveScreenTest(Route.Gists(), gistsFeature, theme = PrimerThemeName.Light) {
        tap("Discover")
        screenshot("discover")
    }

    @Test
    fun gistWithSeveralFiles() = liveScreenTest(Route.Gist("4062045"), gistsFeature) {
        waitForContent()
        screenshot("gist-files")
        tap("Revisions")
        screenshot("gist-revisions")
    }

    @Test
    fun popularGist() = liveScreenTest(Route.Gist("442a6bf555914893e9891c11519de94f"), gistsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("gist-markdown")
        tap("Comments")
        screenshot("gist-comments")
        tap("Forks")
        screenshot("gist-forks")
        tap("Stars")
        screenshot("gist-stars")
    }

    @Test
    fun longFile() = liveScreenTest(Route.Gist("8627fe009c40f57531cb18360106ce95"), gistsFeature) {
        waitForContent()
        screenshot("gist-code")
        tap("microgpt.py")
        screenshot("gist-full-screen")
    }

    @Test
    fun revision() = liveScreenTest(Route.Gist("12fb951a8b893a454b32"), gistsFeature) {
        waitForContent()
        tap("Revisions")
        tap("ab46823")
        screenshot("gist-revision-diff")
    }

    @Test
    fun missingGist() = liveScreenTest(Route.Gist("00000000000000000000"), gistsFeature) {
        waitForContent()
        screenshot("gist-missing")
    }

    @Test
    fun editor() = liveScreenTest(Route.EditGist(), gistsFeature) {
        waitForContent()
        screenshot("gist-new")
    }

    @Test
    fun editorWithFiles() = liveScreenTest(Route.EditGist("12fb951a8b893a454b32"), gistsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("gist-edit")
    }
}
