package io.github.kuucheen.bettergithub.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.app.notifications.IosNotificationPlatform
import io.github.kuucheen.bettergithub.app.widgets.IosWidgetHost
import io.github.kuucheen.bettergithub.app.widgets.SystemWidgets
import io.github.kuucheen.bettergithub.app.widgets.WidgetHost
import io.github.kuucheen.bettergithub.app.widgets.WidgetRefresh
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.CacheDirectory
import io.github.kuucheen.bettergithub.core.data.ColorMode
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.feature.auth.OAuthConfig
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.settings.AppInfo
import io.github.kuucheen.bettergithub.feature.widgets.WidgetStore
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.koin.core.context.startKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

/** Links that start with this instead of `https` open in the app. */
internal const val APP_SCHEME = "bettergithub"

/** What the Xcode project in `iosApp` shows. It has to be created before the app has finished launching. */
class IosApp(version: String, oauthClientId: String, systemWidgets: SystemWidgets) {
    private val scope = MainScope()
    private var incomingUrl by mutableStateOf<String?>(null)
    private val koin = startKoin {
        modules(
            appModules + module {
                single<PlatformActions> { IosPlatformActions() }
                single { OAuthConfig(oauthClientId) }
                single { AppInfo(version) }
                single { IosNotificationPlatform(get(), get(), get(), get(), get(), get(), scope, ::open) } bind NotificationPlatform::class
                single { WidgetStore(FileSystem.SYSTEM, systemWidgets.folder?.toPath() ?: (get<CacheDirectory>().path / "widgets")) }
                single { IosWidgetHost(systemWidgets) } bind WidgetHost::class
                single { WidgetRefresh(get(), get(), scope) }
            },
        )
    }.koin

    init {
        koin.get<IosNotificationPlatform>().start()
        koin.get<WidgetRefresh>().start()
        scope.launch { koin.get<ResponseCache>().trim() }
    }

    fun createScreen(): UIViewController {
        lateinit var controller: UIViewController
        controller = ComposeUIViewController {
            val mode by koin.get<AppSettings>().colorMode.flow.collectAsStateWithLifecycle()
            // The system draws the clock, keyboards and sheets, which have to fit to the app.
            LaunchedEffect(mode) { controller.view.window?.overrideUserInterfaceStyle = mode.toInterfaceStyle() }
            LaunchedEffect(Unit) { followAppIcon(koin.get()) }
            App(incomingUrl) { incomingUrl = null }
        }
        return controller
    }

    /** Every app and website can open links, so nothing in one may do more than open a page. */
    fun open(url: String) {
        val address = url.replaceFirst(Regex("^$APP_SCHEME:", RegexOption.IGNORE_CASE), "https:")
        if (webAddress.matchesAt(address, 0)) incomingUrl = address
    }

    /** Signs in through the read-only proxy in `tools/`, so the app can be tried out without a token. See AGENTS.md. */
    fun signInThroughProxy(address: String) {
        val proxy = GitHubHost(webUrl = "https://github.com", apiUrl = address, graphqlUrl = "$address/graphql", uploadUrl = address)
        scope.launch {
            runCatching { koin.get<AccountManager>().signIn(proxy, token = "read-only") }.onFailure { println("Is the proxy running? $it") }
        }
    }

    private fun ColorMode.toInterfaceStyle() = when (this) {
        ColorMode.System -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        ColorMode.Light -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        ColorMode.Dark -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
    }

    private companion object {
        val webAddress = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    }
}
