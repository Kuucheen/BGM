@file:OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)

package io.github.kuucheen.bettergithub.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
        onNodeWithText("Better GitHub Mobile", substring = true).assertExists()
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
