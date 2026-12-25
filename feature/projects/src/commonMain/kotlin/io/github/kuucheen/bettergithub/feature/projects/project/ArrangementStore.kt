package io.github.kuucheen.bettergithub.feature.projects.project

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Remembers on this device how the user arranged views, because GitHub doesn't let apps save that. */
class ArrangementStore(private val settings: AppSettings) {
    fun load(viewId: String): ViewArrangement? {
        val stored = settings.string(key(viewId), "").value.ifEmpty { return null }
        return try {
            json.decodeFromString(stored)
        } catch (_: SerializationException) {
            null
        }
    }

    /** Null goes back to what GitHub says. */
    fun save(viewId: String, arrangement: ViewArrangement?) {
        settings.string(key(viewId), "").value = arrangement?.let { json.encodeToString(it) }.orEmpty()
    }

    private fun key(viewId: String) = "project_view_$viewId"

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
