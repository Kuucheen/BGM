package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** One stored setting that can be observed. */
class Preference<T> internal constructor(initial: T, private val save: (T) -> Unit) {
    private val state = MutableStateFlow(initial)
    val flow: StateFlow<T> = state.asStateFlow()

    var value: T
        get() = state.value
        set(value) {
            state.value = value
            save(value)
        }
}

enum class ColorMode(val title: String) { System("Sync with system"), Light("Light"), Dark("Dark") }

/** Settings that only affect this app on this device. */
class AppSettings(private val settings: Settings) {
    val colorMode = enum("color_mode", ColorMode.System, ColorMode.entries)

    /** Names of `PrimerThemeName` entries. */
    val lightTheme = string("light_theme", "Light")
    val darkTheme = string("dark_theme", "Dark")
    val increaseContrast = boolean("increase_contrast", false)

    /** Name of an `AppIcon` entry. The apps for Android and iOS watch it and change the icon on the home screen. */
    val appIcon = string("app_icon", "Green")

    val codeWrapLines = boolean("code_wrap_lines", false)
    val codeShowLineNumbers = boolean("code_line_numbers", true)
    val codeFontSize = int("code_font_size", 12)
    val diffIgnoreWhitespace = boolean("diff_ignore_whitespace", false)

    val notificationsEnabled = boolean("notifications_enabled", true)

    /** Only notify about things that involve the user directly, such as mentions and review requests. */
    val notificationsParticipatingOnly = boolean("notifications_participating_only", true)
    val notificationsIntervalMinutes = int("notifications_interval", 15)

    val openLinksInApp = boolean("open_links_in_app", true)

    fun string(key: String, default: String) = Preference(settings.getString(key, default)) { settings.putString(key, it) }

    fun boolean(key: String, default: Boolean) = Preference(settings.getBoolean(key, default)) { settings.putBoolean(key, it) }

    fun int(key: String, default: Int) = Preference(settings.getInt(key, default)) { settings.putInt(key, it) }

    fun <E : Enum<E>> enum(key: String, default: E, entries: List<E>): Preference<E> {
        val stored = settings.getStringOrNull(key)
        return Preference(entries.firstOrNull { it.name == stored } ?: default) { settings.putString(key, it.name) }
    }
}

/** Short lists the app remembers per account: recent searches, recently visited repositories, favorites. */
class RecentStore(private val settings: Settings, private val accounts: AccountManager) {
    private val lists = mutableMapOf<String, MutableStateFlow<List<String>>>()
    private val serializer: KSerializer<List<String>> = ListSerializer(String.serializer())

    fun observe(name: String): StateFlow<List<String>> = list(name).asStateFlow()

    /** Puts [value] first and keeps at most [limit] entries. */
    fun add(name: String, value: String, limit: Int = 20) = change(name) { (listOf(value) + (it - value)).take(limit) }

    fun remove(name: String, value: String) = change(name) { it - value }

    fun set(name: String, values: List<String>) = change(name) { values }

    fun clear(name: String) = change(name) { emptyList() }

    private fun change(name: String, transform: (List<String>) -> List<String>) {
        val list = list(name)
        list.value = transform(list.value)
        settings.putString(key(name), Json.encodeToString(serializer, list.value))
    }

    private fun list(name: String) = lists.getOrPut(key(name)) {
        val stored = settings.getStringOrNull(key(name))
        MutableStateFlow(stored?.let { runCatching { Json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty())
    }.also {
        // Signing out removes the stored list.
        if (it.value.isNotEmpty() && key(name) !in settings.keys) it.value = emptyList()
    }

    private fun key(name: String) = "recent:${accounts.state.value.activeId}:$name"

    companion object {
        const val REPOSITORIES = "repositories"
        const val SEARCHES = "searches"
        const val FAVORITES = "favorites"
    }
}

/** Keeps unsent comments, so that leaving a screen never loses text. Keys look like `cli/cli#12`. */
class DraftStore(private val settings: Settings, private val accounts: AccountManager) {
    fun get(key: String): String = settings.getString(fullKey(key), "")

    fun set(key: String, text: String) {
        if (text.isBlank()) settings.remove(fullKey(key)) else settings.putString(fullKey(key), text)
    }

    fun clear(key: String) = settings.remove(fullKey(key))

    private fun fullKey(key: String) = "draft:${accounts.state.value.activeId}:$key"
}
