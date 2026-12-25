package io.github.kuucheen.bettergithub.feature.profile

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

/** Public profiles as they are on github.com right now. */
@OptIn(ExperimentalTestApi::class)
class ProfileScreensLiveTest {
    private fun show(route: Route, name: String, light: Boolean = false, scrollTo: Int? = null, heightDp: Int = 891) {
        val theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark
        liveScreenTest(route, profileFeature, theme = theme, heightDp = heightDp) {
            waitForContent()
            if (scrollTo != null) {
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(scrollTo)
                waitForContent()
            }
            screenshot(name)
        }
    }

    @Test fun person() = show(Route.User("JakeWharton"), "person", heightDp = 1800)

    @Test fun personWithReadme() = show(Route.User("sindresorhus"), "person-readme", light = true, heightDp = 1800)

    @Test fun organization() = show(Route.User("primer"), "organization", light = true, heightDp = 1500)

    @Test fun repositories() = show(Route.UserRepos("square"), "repositories")

    @Test fun stars() = show(Route.UserStars("JakeWharton"), "stars", light = true)

    @Test fun starLists() = show(Route.UserStars("sindresorhus"), "star-lists")

    @Test fun followers() = show(Route.Followers("octocat"), "followers")

    @Test fun organizations() = show(Route.Organizations("JakeWharton"), "organizations", light = true)

    @Test fun sponsors() = show(Route.Sponsors("sindresorhus"), "sponsors", heightDp = 1500)

    @Test fun people() = show(Route.OrgPeople("primer"), "people")

    @Test fun teams() = show(Route.OrgTeams("primer"), "teams", light = true)
}
