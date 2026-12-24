package io.github.kuucheen.bettergithub.core.data

import android.content.Context
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single<Settings> { SharedPreferencesSettings(androidContext().getSharedPreferences("settings", Context.MODE_PRIVATE)) }
    single<SecureStore> { KeystoreSecureStore(androidContext()) }
    single { CacheDirectory(androidContext().cacheDir.toOkioPath()) }
    single<FileActions> { AndroidFileActions(androidContext(), get()) }
}
