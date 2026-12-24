package io.github.kuucheen.bettergithub

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.kuucheen.bettergithub.app.PlatformActions
import io.github.kuucheen.bettergithub.app.appModules
import io.github.kuucheen.bettergithub.feature.auth.OAuthConfig
import io.github.kuucheen.bettergithub.feature.settings.AppInfo
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class BetterGitHubApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BetterGitHubApplication)
            modules(
                appModules + module {
                    single<PlatformActions> { AndroidPlatformActions(get()) }
                    single { OAuthConfig(BuildConfig.OAUTH_CLIENT_ID) }
                    single { AppInfo(BuildConfig.VERSION_NAME, openLinkSettings()) }
                },
            )
        }
    }
    /** The list of links this app may open. Before Android 12 the system asks the user instead, so there is nothing to set up. */
    private fun openLinkSettings(): (() -> Unit)? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val settings = Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.fromParts("package", packageName, null))
        return { startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
