package io.github.kuucheen.bettergithub.feature.home

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.Preference

enum class HomeSection(val title: String) {
    Attention("Needs your attention"),
    Work("My work"),
    Favorites("Favorites"),
    Recent("Recently visited"),
    Activity("Activity"),
}

/** The order of all entries of an enum, and which of them the user hid. */
data class Arrangement<E : Enum<E>>(val order: List<E>, val hidden: Set<E> = emptySet()) {
    val visible: List<E> get() = order.filter { it !in hidden }

    fun toggle(entry: E) = copy(hidden = if (entry in hidden) hidden - entry else hidden + entry)

    /** `Work,-Recent,Activity`: hidden entries start with a minus. */
    fun serialize(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /** Entries missing in [text], for example because a newer version of the app added them, are put last and visible. */
        fun <E : Enum<E>> parse(text: String, entries: List<E>): Arrangement<E> {
            val stored = text.split(',').mapNotNull { part ->
                entries.firstOrNull { it.name == part.removePrefix("-") }?.let { it to part.startsWith('-') }
            }.distinctBy { it.first }
            val order = stored.map { it.first }
            return Arrangement(order + (entries - order.toSet()), stored.filter { it.second }.map { it.first }.toSet())
        }
    }
}

/** What the user chose to see on the start page. */
class HomeSettings(settings: AppSettings) {
    /** Serialized [Arrangement]s. */
    val sections: Preference<String> = settings.string("home_sections", "")
    val workItems: Preference<String> = settings.string("home_work_items", "")

    /** Names of the hidden [ActivityKind]s, separated by commas. */
    val hiddenActivity: Preference<String> = settings.string("home_hidden_activity", ActivityKind.Pushes.name)
}
