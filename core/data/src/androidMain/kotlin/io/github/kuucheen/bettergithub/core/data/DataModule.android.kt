package io.github.kuucheen.bettergithub.core.data

import android.content.Context
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

private fun storedSettings(context: Context): Settings =
    SharedPreferencesSettings(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

/** For code that Android runs without starting the app. Everything else injects [AppSettings]. */
fun appSettings(context: Context) = AppSettings(storedSettings(context))

actual val platformModule: Module = module {
    single { storedSettings(androidContext()) }
    single<SecureStore> { KeystoreSecureStore(androidContext()) }
    single { CacheDirectory(androidContext().cacheDir.toOkioPath()) }
    single<FileActions> { AndroidFileActions(androidContext(), get()) }
}
