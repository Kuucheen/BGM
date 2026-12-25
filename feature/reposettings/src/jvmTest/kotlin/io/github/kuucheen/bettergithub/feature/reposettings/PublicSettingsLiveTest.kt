package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

/** The few settings GitHub shows to everybody, with real data. */
@OptIn(ExperimentalTestApi::class)
class PublicSettingsLiveTest {
    private fun show(repo: RepoId, path: String?, name: String, expected: String) =
        liveScreenTest(Route.RepoSettings(repo, path), reposettingsFeature, theme = PrimerThemeName.Light) {
            waitForContent()
            compose.onNodeWithText(expected).assertExists()
            screenshot(name)
        }

    @Test fun menuWithoutAccess() = show(RepoId("primer", "react"), null, "live-no-access", "Only for administrators")

    @Test fun rulesets() = show(RepoId("primer", "react"), "rules", "live-rulesets", "Managed by the organization or enterprise")

    @Test fun ruleset() = show(RepoId("JetBrains", "compose-multiplatform"), "rules/12803783", "live-ruleset", "Require a pull request before merging")
}
