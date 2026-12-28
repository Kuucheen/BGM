package io.github.kuucheen.bettergithub.core.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.compose.setSingletonImageLoaderFactory
import io.github.kuucheen.bettergithub.core.data.dataModule
import io.github.kuucheen.bettergithub.core.data.platformModule
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.ToastHost
import io.github.kuucheen.bettergithub.core.designsystem.Toaster
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.network.createHttpClient
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.core.ui.createImageLoader
import io.github.kuucheen.bettergithub.core.ui.uiModule
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.module

private const val PROXY_PORT = 8787

/** Records where a screen navigated to, and follows it if the feature under test has that screen. */
class TestNavigator(start: Route) : Navigator {
    val stack = mutableStateListOf<NavKey>(start)
    val openedUrls = mutableListOf<String>()

    override fun navigate(route: Route) { stack.add(route) }
    override fun replace(route: Route) { stack[stack.lastIndex] = route }
    override fun closeRepo(repo: RepoId) { stack.removeAll { (it as Route).belongsTo(repo) } }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun openUrl(url: String) { GitHubLinks.parse(url)?.let(::navigate) ?: openInBrowser(url) }
    override fun openInBrowser(url: String) { openedUrls += url }
    override fun share(url: String) { openedUrls += url }
    override fun webUrl(route: Route): String? = route.webPath?.let { "https://github.com/$it" }
}

@OptIn(ExperimentalTestApi::class)
class ScreenTestScope internal constructor(
    val compose: DesktopComposeUiTest,
    val navigator: TestNavigator,
) {
    /** Waits until nothing on screen shows a spinner any more, then gives images a moment to appear. */
    fun waitForContent(timeoutMillis: Long = 20_000, settleMillis: Long = 1_200) {
        val end = System.currentTimeMillis() + timeoutMillis
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < end) {
            compose.mainClock.advanceTimeBy(64)
            compose.waitForIdle()
            Thread.sleep(20)
            if (compose.onAllNodesWithContentDescription("Loading").fetchSemanticsNodes().isNotEmpty()) quietSince = System.currentTimeMillis()
            if (System.currentTimeMillis() - quietSince > settleMillis) return
        }
    }

    /** Writes what is on screen to `build/screenshots/<name>.png` of the module. */
    fun screenshot(name: String) {
        val roots = compose.onAllNodes(isRoot())
        // Dialogs, sheets and menus are roots of their own; the last one is on top.
        repeat(roots.fetchSemanticsNodes().size) { index ->
            val bitmap = roots[index].captureToImage().asSkiaBitmap()
            val suffix = if (index == 0) "" else "-overlay$index"
            val file = File("build/screenshots/$name$suffix.png")
            file.parentFile.mkdirs()
            file.writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}

/** True while `tools/api-proxy.mjs` is running. Tests with real data are skipped without it. */
fun isApiProxyRunning(): Boolean = runCatching {
    Socket().use { it.connect(InetSocketAddress("127.0.0.1", PROXY_PORT), 300) }
}.isSuccess

/**
 * Shows [route] on a virtual phone with real data from github.com, through the read-only proxy in `tools/`.
 * Does nothing when the proxy isn't running, so these tests never fail a normal build.
 */
@OptIn(ExperimentalTestApi::class)
fun liveScreenTest(
    route: Route,
    vararg features: Feature,
    theme: PrimerThemeName = PrimerThemeName.Dark,
    widthDp: Int = 411,
    heightDp: Int = 891,
    extraModule: Module = module { },
    test: ScreenTestScope.() -> Unit,
) {
    if (!isApiProxyRunning()) {
        println("Skipped: start the proxy with `node tools/api-proxy.mjs` to run this test.")
        return
    }
    val url = "http://127.0.0.1:$PROXY_PORT"
    val proxy = GitHubHost("https://github.com", url, "$url/graphql", url)
    screenTest(
        route,
        *features,
        theme = theme,
        widthDp = widthDp,
        heightDp = heightDp,
        extraModule = module {
            includes(extraModule)
            single<SessionProvider> { SessionProvider { Session(proxy, null, "test") } }
        },
        test = test,
    )
}

/** Like [liveScreenTest], but with whatever client [extraModule] provides, for example one with a mock engine. */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
fun screenTest(
    route: Route,
    vararg features: Feature,
    theme: PrimerThemeName = PrimerThemeName.Dark,
    widthDp: Int = 411,
    heightDp: Int = 891,
    extraModule: Module = module { },
    test: ScreenTestScope.() -> Unit,
) {
    val scale = 2f
    startKoin {
        allowOverride(true)
        modules(listOf(platformModule, dataModule, uiModule) + features.map { it.module } + extraModule)
    }
    val images = createHttpClient()
    // The loader is shared by all tests of a run, and would keep using the closed client of the previous one.
    SingletonImageLoader.reset()
    try {
        runDesktopComposeUiTest((widthDp * scale).toInt(), (heightDp * scale).toInt()) {
            val navigator = TestNavigator(route)
            setContent {
                setSingletonImageLoaderFactory { createImageLoader(it, images) }
                val toaster = Toaster(rememberCoroutineScope())
                PrimerTheme(theme.colors()) {
                    CompositionLocalProvider(
                        LocalDensity provides Density(scale),
                        LocalNavigator provides navigator,
                        LocalToaster provides remember { toaster },
                    ) {
                        Box(Modifier.fillMaxSize().background(PrimerTheme.colors.background.default)) {
                            NavDisplay(
                                backStack = navigator.stack,
                                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                                entryProvider = entryProvider(
                                    fallback = { key -> androidx.navigation3.runtime.NavEntry(key) { androidx.compose.material3.Text("No screen for $key in this test") } },
                                ) { features.forEach { it.entries(this) } },
                            )
                            ToastHost(LocalToaster.current)
                        }
                    }
                }
            }
            ScreenTestScope(this, navigator).test()
        }
    } finally {
        stopKoin()
        images.close()
    }
}
