package io.github.kuucheen.bettergithub.feature.copilot.automations

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

@Serializable
internal data class AutomationResponse(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val type: String? = null,
    val triggers: JsonObject = JsonObject(emptyMap()),
    val tools: List<String> = emptyList(),
    val model: String? = null,
    val prompt: String? = null,
    val updatedAt: Instant,
    /** Only in the list of all repositories. */
    val repository: Repository? = null,
) {
    @Serializable
    data class Repository(val owner: String, val name: String)
}

/** A prompt that Copilot runs by itself, on a schedule or when something happens in the repository. */
@Immutable
internal data class Automation(
    val id: String,
    val repo: RepoId,
    val name: String,
    val isEnabled: Boolean,
    val isShared: Boolean,
    val triggers: List<Trigger>,
    val tools: List<String>,
    val model: String?,
    val updatedAt: Instant,
    /** Null until the details are loaded. */
    val prompt: String?,
)

@Immutable
internal data class Trigger(val title: String, val isSchedule: Boolean, val conditions: List<String> = emptyList())

/** [repo] is the repository that was asked for; null when the answer names one itself. */
internal fun AutomationResponse.toAutomation(repo: RepoId?): Automation? {
    val owner = repo ?: repository?.let { RepoId(it.owner, it.name) } ?: return null
    return Automation(
        id = id,
        repo = owner,
        name = name,
        isEnabled = enabled,
        isShared = type == "shared",
        triggers = triggers.flatMap { (key, value) -> (value as? JsonObject)?.let { describeTrigger(key, it) }.orEmpty() },
        tools = tools,
        model = model,
        updatedAt = updatedAt,
        prompt = prompt,
    )
}

private val WEEKDAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

/** GitHub adds triggers often, so all but schedules are described by their name: `issue_labeled` is "Issue labeled". */
internal fun describeTrigger(key: String, config: JsonObject): List<Trigger> {
    if (key == "interval") return config.strings("cadence").map { Trigger(describeSchedule(it, config), isSchedule = true) }
    val conditions = listOfNotNull(
        config.strings("labels").joinToString().ifEmpty { null }?.let { "Labels: $it" },
        config.strings("paths").joinToString().ifEmpty { null }?.let { "Files: $it" },
        (config["query"] as? JsonPrimitive)?.contentOrNull?.ifBlank { null },
    )
    return listOf(Trigger(key.replace('_', ' ').replaceFirstChar { it.uppercase() }, isSchedule = false, conditions))
}

private fun describeSchedule(cadence: String, config: JsonObject): String {
    val time = listOf("hour_utc", "minute_utc").joinToString(":") { "${config.int(it) ?: 0}".padStart(2, '0') } + " UTC"
    return when (cadence) {
        "hourly" -> "Every hour"
        "daily" -> "Every day at $time"
        // GitHub runs weekly schedules on Monday unless they say otherwise.
        "weekly" -> "Every ${WEEKDAYS.getOrElse(config.int("day_of_week") ?: 1) { WEEKDAYS[1] }} at $time"
        else -> cadence.replaceFirstChar { it.uppercase() }
    }
}

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.strings(key: String): List<String> = (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
