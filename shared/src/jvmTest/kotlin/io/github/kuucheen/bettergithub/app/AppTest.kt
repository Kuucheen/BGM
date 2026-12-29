@file:OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)

package io.github.kuucheen.bettergithub.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.ColorMode
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.testing.isApiProxyRunning
import io.github.kuucheen.bettergithub.feature.auth.OAuthConfig
import io.github.kuucheen.bettergithub.feature.settings.AppInfo
import java.io.File
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

class AppTest {
    private val platform = module {
        single<PlatformActions> {
            object : PlatformActions {
                override fun openInBrowser(url: String) = Unit
                override fun share(url: String) = Unit
            }
        }
        single { OAuthConfig("") }
        single { AppInfo("test") }
    }

    private val koin = startKoin { modules(appModules + platform) }.koin

    @AfterTest
    fun stop() = stopKoin()

    @Test
    fun everyRouteHasAScreen() {
        val registered = mutableSetOf<KClass<*>>()
        entryProvider<NavKey> {
            features.forEach { it.entries(this) }
            // The builder refuses to register a screen twice, which tells that there is one already.
            routes(Route::class).forEach { route ->
                if (runCatching { addEntryProvider(route) { } }.isFailure) registered += route
            }
        }
        assertEquals(emptyList(), (routes(Route::class) - registered).map { it.simpleName })
    }

    private fun routes(type: KClass<out Route>): List<KClass<out Route>> =
        type.sealedSubclasses.flatMap { if (it.isSealed) routes(it) else listOf(it) }.distinct()

    @Test
    fun startsWithSignIn() = show(411, 891) {
        settle()
        screenshot("app-signed-out")
        onNodeWithText("BGM", substring = true).assertExists()
    }

    @Test
    fun tappingHomeAgainReturnsToTheTop() {
        if (!isApiProxyRunning()) return
        signInThroughProxy()
        show(360, 560) {
            settle()
            fun top() = onNodeWithContentDescription("Customize home")
            top().assertIsDisplayed()
            onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(2)
            top().assertDoesNotExist()
            onNodeWithText("Home").performClick()
            waitForIdle()
            top().assertIsDisplayed()
        }
    }

    @Test
    fun profileToRepositorySettingsAndBack() {
        if (!isApiProxyRunning()) return
        signInThroughProxy()
        val url = mutableStateOf<String?>(null)
        SingletonImageLoader.reset()
        runDesktopComposeUiTest(720, 1440) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { App(url.value) { url.value = null } } }
            onNodeWithText("Profile").performClick()
            settle()
            val repository = "https://github.com/Kuucheen/BGM"
            url.value = repository
            settle()
            fun settingsAndBack(tab: String) {
                // Only administrators have a Settings tab. Everyone can follow a link to the page.
                val settings = onNodeWithText("Settings").takeIf { onAllNodes(hasText("Settings")).fetchSemanticsNodes().isNotEmpty() }
                val left = settings?.performScrollTo()?.fetchSemanticsNode()?.positionInRoot?.x
                if (settings != null) settings.performClick() else url.value = "$repository/settings"
                settle()
                onNodeWithContentDescription("Back").performClick()
                settle()
                onNode(hasText(tab) and isSelected()).assertExists()
                if (settings != null) assertEquals(left, settings.fetchSemanticsNode().positionInRoot.x)
            }
            settingsAndBack("Code")
            selectInsights()
            settingsAndBack("Insights")
        }
    }

    private fun DesktopComposeUiTest.selectInsights() {
        val insights = onNodeWithText("Insights").performScrollTo()
        val left = insights.fetchSemanticsNode().positionInRoot.x
        mainClock.autoAdvance = false
        try {
            insights.performClick()
            repeat(20) {
                mainClock.advanceTimeByFrame()
                // Both screens may be composed for one frame. Bold text can change the width by a few pixels.
                val tabs = onAllNodes(hasText("Insights")).fetchSemanticsNodes()
                assertTrue(tabs.isNotEmpty())
                tabs.forEach { assertEquals(left, it.positionInRoot.x, 12f) }
            }
        } finally {
            mainClock.autoAdvance = true
        }
        settle()
        insights.assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun opensLinks() {
        if (!isApiProxyRunning()) return
        signInThroughProxy()
        show(411, 891, "https://github.com/cli/cli") {
            waitUntil(timeoutMillis = 20_000) { onAllNodes(hasText("Issues", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            settle()
            screenshot("app-repo")
            onNodeWithText("Issues", substring = true).performClick()
            settle()
            screenshot("app-issues")
        }
    }

    @Test
    fun repositorySearchStartsScopedAndReadyToType() {
        if (!isApiProxyRunning()) return
        signInThroughProxy()
        show(360, 720, "https://github.com/cli/cli") {
            settle()
            onNodeWithContentDescription("Search this repository").performClick()
            onNodeWithText("repo:cli/cli ").assertIsFocused().performTextInput("config")
            onNodeWithText("In cli/cli").performClick()
            onNodeWithText("Code").assertIsSelected()
            onNodeWithText("repo:cli/cli config").assertExists()
        }
    }

    @Test
    fun usesTheSpaceOfTablets() {
        if (!isApiProxyRunning()) return
        signInThroughProxy()
        koin.get<AppSettings>().colorMode.value = ColorMode.Light
        show(1100, 800, "https://github.com/cli/cli/pull/9000") {
            settle()
            screenshot("app-tablet")
        }
    }

    /** Settings show the account they were opened with, which must not be the one from before the switch. */
    @Test
    fun switchingAccountsLeavesNothingOfTheOldOneBehind() {
        if (!isApiProxyRunning()) return
        signInThroughProxy("https://git.example.com")
        signInThroughProxy()
        val accounts = koin.get<AccountManager>()
        val url = mutableStateOf<String?>("https://github.com/settings")
        SingletonImageLoader.reset()
        runDesktopComposeUiTest(822, 1782) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { App(url.value) { url.value = null } } }
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("· github.com", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            accounts.switchTo(accounts.state.value.accounts.first { it.host.name == "git.example.com" }.id)
            url.value = "https://git.example.com/settings"
            waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("· git.example.com", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            onNode(hasText("· github.com", substring = true)).assertDoesNotExist()
        }
    }

    private fun signInThroughProxy(webUrl: String = "https://github.com") {
        val url = "http://127.0.0.1:8787"
        runBlocking { koin.get<AccountManager>().signIn(GitHubHost(webUrl, url, "$url/graphql", url), "test") }
    }

    private fun show(width: Int, height: Int, url: String? = null, test: DesktopComposeUiTest.() -> Unit) {
        SingletonImageLoader.reset()
        runDesktopComposeUiTest(width * 2, height * 2) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(2f)) { App(url) } }
            test()
        }
    }

    private fun DesktopComposeUiTest.settle() {
        var quietSince = System.currentTimeMillis()
        val end = quietSince + 20_000
        while (System.currentTimeMillis() < end && System.currentTimeMillis() - quietSince < 1_500) {
            mainClock.advanceTimeBy(64)
            waitForIdle()
            Thread.sleep(20)
            if (onAllNodesWithContentDescription("Loading").fetchSemanticsNodes().isNotEmpty()) quietSince = System.currentTimeMillis()
        }
    }

    private fun DesktopComposeUiTest.screenshot(name: String) {
        val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
        File("build/screenshots/$name.png").apply { parentFile.mkdirs() }.writeBytes(image.bytes)
    }
}
