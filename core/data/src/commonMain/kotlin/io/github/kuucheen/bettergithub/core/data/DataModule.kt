package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.Settings
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.network.createHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path
import okio.SYSTEM
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/** Where the platform keeps files that may be deleted at any time. */
class CacheDirectory(val path: Path)

/** Provides [Settings], [SecureStore], [CacheDirectory] and [FileActions]. */
expect val platformModule: Module

val dataModule = module {
    single { createHttpClient() }
    single { ResponseCache(FileSystem.SYSTEM, get<CacheDirectory>().path / "responses", Dispatchers.IO) }
    single { AccountManager(get(), get(), get(), get()) } bind SessionProvider::class
    single { GitHubClient(get(), get(), get()) }
    single { AppSettings(get<Settings>()) }
    single { RecentStore(get(), get()) }
    single { DraftStore(get(), get()) }
}
