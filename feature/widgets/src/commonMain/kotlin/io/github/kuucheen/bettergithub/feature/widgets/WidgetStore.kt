package io.github.kuucheen.bettergithub.feature.widgets

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path

/** Keeps the last content of every widget as files: widgets are drawn while the app isn't running, and on iOS by another process. */
class WidgetStore(private val fileSystem: FileSystem, private val directory: Path) {
    private val _revision = MutableStateFlow(0)

    /** Changes whenever something here does. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun setup(): WidgetSetup? = read(SETUP, WidgetSetup.serializer())

    /** Content of another account than before is removed, so that it never shows up again. Returns false if nothing is new. */
    fun setUp(setup: WidgetSetup): Boolean {
        val previous = setup()
        if (previous == setup) return false
        if (previous?.accountId != setup.accountId) clear()
        write(SETUP, WidgetSetup.serializer(), setup)
        return true
    }

    fun content(key: WidgetKey): WidgetContent? = read(fileName(key), WidgetContent.serializer())

    fun put(key: WidgetKey, content: WidgetContent) = write(fileName(key), WidgetContent.serializer(), content)

    /** Makes widgets look again at everything they depend on. */
    fun touch() = _revision.update { it + 1 }

    private fun clear() {
        try {
            fileSystem.deleteRecursively(directory)
        } catch (_: IOException) {
            // There was nothing yet.
        }
    }

    /** Names of repositories are not case sensitive, but file systems can be. Neither part of one can contain a comma. */
    private fun fileName(key: WidgetKey) =
        listOfNotNull(key.kind.name, key.repository?.lowercase()?.replace('/', ',')).joinToString("-") + ".json"

    private fun <T> read(name: String, serializer: KSerializer<T>): T? = try {
        json.decodeFromString(serializer, fileSystem.read(directory / name) { readUtf8() })
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        // Written by another version of the app.
        null
    }

    private fun <T> write(name: String, serializer: KSerializer<T>, value: T) {
        try {
            fileSystem.createDirectories(directory)
            // Written to a temporary file first, so that no widget sees half of it.
            val temporary = directory / "$name.tmp"
            fileSystem.write(temporary) { writeUtf8(json.encodeToString(serializer, value)) }
            fileSystem.atomicMove(temporary, directory / name)
        } catch (_: IOException) {
            // The widgets keep showing what they did before.
        }
        touch()
    }

    private companion object {
        const val SETUP = "setup.json"
        val json = Json { ignoreUnknownKeys = true }
    }
}
