package io.github.kuucheen.bettergithub

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.kuucheen.bettergithub.app.PlatformActions
import io.github.kuucheen.bettergithub.app.appModules
import io.github.kuucheen.bettergithub.app.widgets.WidgetHost
import io.github.kuucheen.bettergithub.app.widgets.WidgetSync
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.feature.auth.OAuthConfig
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.settings.AppInfo
import io.github.kuucheen.bettergithub.feature.widgets.WidgetStore
import io.github.kuucheen.bettergithub.notifications.AndroidNotificationPlatform
import io.github.kuucheen.bettergithub.notifications.SystemNotifications
import io.github.kuucheen.bettergithub.widgets.AndroidWidgetHost
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.bind
import org.koin.dsl.module

class BetterGitHubApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@BetterGitHubApplication)
            modules(
                appModules + module {
                    single<PlatformActions> { AndroidPlatformActions(get()) }
                    single { OAuthConfig(BuildConfig.OAUTH_CLIENT_ID) }
                    single { AppInfo(BuildConfig.VERSION_NAME, openLinkSettings()) }
                    single { SystemNotifications(get()) }
                    single { AndroidNotificationPlatform(androidApplication(), get(), get(), get(), get()) } bind NotificationPlatform::class
                    single { WidgetStore(FileSystem.SYSTEM, noBackupFilesDir.toOkioPath() / "widgets") }
                    single { AndroidWidgetHost(get(), get()) } bind WidgetHost::class
                },
            )
        }.koin
        val scope = MainScope()
        scope.launch { koin.get<ResponseCache>().trim() }
        koin.get<AndroidNotificationPlatform>().start(scope)
        koin.get<WidgetSync>().start(scope)
        scope.launch {
            koin.get<AccountManager>().state.map { it.active }.distinctUntilChanged().collect { AppShortcuts.update(this@BetterGitHubApplication, it) }
        }
    }

    /** The list of links this app may open. Before Android 12 the system asks the user instead, so there is nothing to set up. */
    private fun openLinkSettings(): (() -> Unit)? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val settings = Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.fromParts("package", packageName, null))
        return { startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
