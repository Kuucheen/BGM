package io.github.kuucheen.bettergithub.feature.releases

import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

class ReleasesScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val okio = RepoId("square", "okio")

    @Test
    fun releases() = liveScreenTest(Route.Releases(cli), releasesFeature, heightDp = 1500) {
        waitForContent()
        screenshot("releases")
    }

    @Test
    fun release() = liveScreenTest(Route.Release(cli), releasesFeature, theme = PrimerThemeName.Light, heightDp = 1900) {
        waitForContent()
        screenshot("release")
    }

    @Test
    fun tagWithoutRelease() = liveScreenTest(Route.Release(okio, "okio-parent-1.0.0"), releasesFeature) {
        waitForContent()
        screenshot("tag-without-release")
    }

    @Test
    fun tags() = liveScreenTest(Route.Tags(okio), releasesFeature) {
        waitForContent()
        screenshot("tags")
    }

    @Test
    fun editRelease() = liveScreenTest(Route.EditRelease(cli, "v2.60.0"), releasesFeature, theme = PrimerThemeName.Light, heightDp = 1500) {
        waitForContent()
        screenshot("edit-release")
    }

    @Test
    fun packages() = liveScreenTest(Route.Packages("cli"), releasesFeature) {
        waitForContent()
        screenshot("packages")
    }

    @Test
    fun deployments() = liveScreenTest(Route.Deployments(cli), releasesFeature, heightDp = 1200) {
        waitForContent()
        screenshot("deployments")
    }
}
