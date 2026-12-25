package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * The settings GitHub returns as one long list of properties, by their names in the REST API.
 * Most of them are missing for people who don't own the organization.
 */
@Immutable
data class OrgOptions(private val values: JsonObject) {
    val isOwner: Boolean get() = BASE_PERMISSION in values

    fun text(key: String): String = primitive(key)?.contentOrNull.orEmpty()

    fun isOn(key: String): Boolean? = primitive(key)?.booleanOrNull

    fun with(changes: Map<String, JsonPrimitive>) = OrgOptions(JsonObject(values + changes))

    /** The current values of what [changes] is about to replace. */
    fun before(changes: Map<String, JsonPrimitive>): Map<String, JsonPrimitive> = changes.keys.associateWith { primitive(it) ?: JsonPrimitive("") }

    private fun primitive(key: String) = values[key] as? JsonPrimitive

    companion object {
        const val BASE_PERMISSION = "default_repository_permission"
    }
}

class OrgOptionsModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    val options: Loader<OrgOptions> = loader { github.cachedGet<JsonObject>("/orgs/$org").map { Cached(OrgOptions(it.value), it.isFresh) } }

    fun change(key: String, value: Boolean) = change(mapOf(key to JsonPrimitive(value)))

    fun change(key: String, value: String) = change(mapOf(key to JsonPrimitive(value)))

    fun saveTexts(texts: Map<String, String>) = change(texts.mapValues { JsonPrimitive(it.value.trim()) }) { showMessage("Saved") }

    private fun change(changes: Map<String, JsonPrimitive>, onDone: () -> Unit = {}) {
        val key = changes.keys.joinToString()
        if (key in running.value) return
        val before = options.state.value.valueOrNull?.before(changes) ?: return
        options.update { it.with(changes) }
        action(key, onError = { options.update { it.with(before) } }) {
            github.patch<Unit>("/orgs/$org", JsonObject(changes))
            onDone()
        }
    }
}
