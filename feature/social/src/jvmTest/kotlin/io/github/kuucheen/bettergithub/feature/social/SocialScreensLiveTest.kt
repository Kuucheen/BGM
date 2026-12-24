package io.github.kuucheen.bettergithub.feature.social

import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

class SocialScreensLiveTest {
    private val repo = RepoId("cli", "cli")

    @Test
    fun stargazers() = liveScreenTest(Route.Stargazers(repo), socialFeature) {
        waitForContent()
        screenshot("stargazers")
    }

    @Test
    fun forks() = liveScreenTest(Route.Forks(repo), socialFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("forks")
    }
}
