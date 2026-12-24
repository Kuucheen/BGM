package io.github.kuucheen.bettergithub

import android.app.Application
import io.github.kuucheen.bettergithub.app.PlatformActions
import io.github.kuucheen.bettergithub.app.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class BetterGitHubApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BetterGitHubApplication)
            modules(appModules + module { single<PlatformActions> { AndroidPlatformActions(get()) } })
        }
    }
}
