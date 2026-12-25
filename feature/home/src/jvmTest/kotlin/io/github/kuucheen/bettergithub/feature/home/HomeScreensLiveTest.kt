package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.Settings
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import java.util.Properties
import kotlin.test.Test
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import org.koin.dsl.module

@OptIn(ExperimentalTestApi::class)
class HomeScreensLiveTest {
    /** Shows the public feed of somebody who follows many people, with some favorites. */
    private val account = module {
        single<Settings> {
            val host = """{"webUrl":"https://github.com","apiUrl":"https://api.github.com","graphqlUrl":"https://api.github.com/graphql","uploadUrl":"https://uploads.github.com"}"""
            val user = """{"host":$host,"userId":887,"login":"mislav","name":"Mislav","avatarUrl":"https://avatars.githubusercontent.com/u/887"}"""
            PropertiesSettings(Properties()).apply {
                putString("accounts", """{"accounts":[$user],"activeId":"887@github.com"}""")
                putString("recent:887@github.com:${RecentStore.FAVORITES}", repositories("cli/cli", "primer/react"))
                putString("recent:887@github.com:${RecentStore.REPOSITORIES}", repositories("square/okio", "JetBrains/kotlin"))
            }
        }
    }

    private fun repositories(vararg names: String) = buildJsonArray { names.forEach { add(it) } }.toString()

    @Test
    fun home() = liveScreenTest(Route.Home, homeFeature, heightDp = 1500, extraModule = account) {
        waitForContent()
        screenshot("home")
    }

    @Test
    fun activity() = liveScreenTest(Route.Home, homeFeature, theme = PrimerThemeName.Light, extraModule = account) {
        waitForContent()
        repeat(2) { compose.onAllNodes(hasScrollToNodeAction()).onFirst().performTouchInput { swipeUp() } }
        waitForContent()
        screenshot("home-activity")
    }

    @Test
    fun customize() = liveScreenTest(Route.Home, homeFeature, theme = PrimerThemeName.Light, extraModule = account) {
        waitForContent()
        compose.onNodeWithContentDescription("Customize home").performClick()
        waitForContent()
        screenshot("home-customize")
    }
}
