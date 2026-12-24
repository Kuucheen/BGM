package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.PropertiesSettings
import com.russhwolf.settings.Settings
import java.nio.file.Files
import java.util.Properties
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.module

/** The JVM is only used for tests and previews, so nothing is kept beyond the process. */
actual val platformModule: Module = module {
    single<Settings> { PropertiesSettings(Properties()) }
    single<SecureStore> { InMemorySecureStore() }
    single { CacheDirectory(Files.createTempDirectory("better-github").toOkioPath()) }
    single<FileActions> { NoFileActions }
}

class InMemorySecureStore : SecureStore {
    private val values = mutableMapOf<String, String>()
    override fun get(key: String): String? = values[key]
    override fun put(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

private object NoFileActions : FileActions {
    override fun download(url: String, fileName: String, accept: String?) = Unit
    override suspend fun save(bytes: ByteArray, fileName: String, mimeType: String): String = "Saved $fileName"
}
