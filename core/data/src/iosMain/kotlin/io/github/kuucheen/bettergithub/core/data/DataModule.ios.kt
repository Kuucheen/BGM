package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.Settings
import okio.Path.Companion.toPath
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

actual val platformModule: Module = module {
    single<Settings> { NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults) }
    single<SecureStore> { KeychainSecureStore() }
    single { CacheDirectory(folder(NSCachesDirectory)) }
    single<FileActions> { IosFileActions(folder(NSDocumentDirectory), get()) }
}

private fun folder(directory: NSSearchPathDirectory) =
    (NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String).toPath()
