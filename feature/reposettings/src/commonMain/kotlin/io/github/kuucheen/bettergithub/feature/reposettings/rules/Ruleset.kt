package io.github.kuucheen.bettergithub.feature.reposettings.rules

import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.reposettings.branches.StatusCheck
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

enum class RulesetTarget(val api: String, val title: String, val refPrefix: String) {
    Branch("branch", "Branch", "refs/heads/"),
    Tag("tag", "Tag", "refs/tags/"),
    Push("push", "Push", ""),
    Repository("repository", "Repository", ""),
    ;

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.api == name } ?: Branch
    }
}

enum class Enforcement(val api: String, val title: String, val description: String) {
    Active("active", "Active", "Rules will be enforced"),
    Evaluate("evaluate", "Evaluate", "Allow admins to test rules before enforcing them"),
    Disabled("disabled", "Disabled", "Do not enforce the ruleset"),
    ;

    companion object {
        fun of(name: String) = entries.firstOrNull { it.api == name } ?: Disabled
    }
}

@Serializable
data class RulesetSummary(
    val id: Long,
    val name: String,
    val target: String? = null,
    val sourceType: String? = null,
    val source: String,
    val enforcement: String,
) {
    /** Rulesets of the organization or enterprise can only be changed there. */
    val isOwn: Boolean get() = sourceType == null || sourceType == "Repository"
}

/** [parameters] stay as GitHub sent them, so that options the app doesn't know survive a change. */
@Serializable
data class Rule(val type: String, val parameters: JsonObject? = null)

/** Someone who may ignore a ruleset. There is no [actorId] for deploy keys. */
@Serializable
data class BypassActor(val actorId: Long? = null, val actorType: String, val bypassMode: String = "always") {
    /** The same exception, whatever its mode. */
    val key get() = actorType to actorId
}

/** Both what GitHub answers and what the form changes. */
@Serializable
data class Ruleset(
    val id: Long = 0,
    val name: String = "",
    val target: String = RulesetTarget.Branch.api,
    val sourceType: String? = null,
    val source: String = "",
    val enforcement: String = Enforcement.Active.api,
    /** Null if the user may not know. */
    val bypassActors: List<BypassActor>? = null,
    val conditions: JsonObject? = null,
    val rules: List<Rule> = emptyList(),
) {
    val kind get() = RulesetTarget.of(target)
    val isOwn: Boolean get() = sourceType == null || sourceType == "Repository"

    val included: List<String> get() = refs("include")
    val excluded: List<String> get() = refs("exclude")

    fun rule(type: RuleType): Rule? = rules.firstOrNull { it.type == type.api }

    /** Turns a rule on with its default options, or off. */
    fun toggle(type: RuleType, on: Boolean): Ruleset =
        copy(rules = rules.filter { it.type != type.api } + if (on) listOf(Rule(type.api, type.defaults)) else emptyList())

    fun withParameter(type: RuleType, name: String, value: Any): Ruleset =
        copy(
            rules = rules.map { if (it.type == type.api) it.copy(
                parameters = JsonObject(it.parameters.orEmpty() + jsonBody(name to value)),
            ) else it },
        )

    fun withRefs(included: List<String> = this.included, excluded: List<String> = this.excluded): Ruleset {
        val refName = (conditions?.get("ref_name") as? JsonObject).orEmpty() + jsonBody("include" to included, "exclude" to excluded)
        return copy(conditions = JsonObject(conditions.orEmpty() + ("ref_name" to JsonObject(refName))))
    }

    private fun refs(list: String): List<String> = ((conditions?.get("ref_name") as? JsonObject)?.get(list)).strings()

    /** Why the ruleset can't be saved. */
    val problem: String?
        get() = when {
            name.isBlank() -> "Enter a name for the ruleset."
            rule(
                RuleType.StatusChecks,
            )?.parameters?.let { requiredChecks(it).isEmpty() } == true -> "Add a status check, or don't require any."
            rule(RuleType.Deployments)?.parameters?.get(
                "required_deployment_environments",
            ).strings().isEmpty() && rule(RuleType.Deployments) != null ->
                "Choose the environments that must be deployed to."
            RuleType.entries.any { type -> type.listParameter?.let { rule(
                type,
            ) != null && rule(type)?.parameters?.get(it).strings().isEmpty() } == true } ->
                "Add at least one path or extension to restrict."
            else -> null
        }

    /** The whole ruleset, because GitHub replaces the lists it is sent. */
    fun toBody(): JsonObject = jsonBody(
        "name" to name.trim(),
        "target" to target,
        "enforcement" to enforcement,
        "bypass_actors" to bypassActors?.map { actor ->
            jsonBody("actor_id" to actor.actorId, "actor_type" to actor.actorType, "bypass_mode" to actor.bypassMode)
        },
        "conditions" to conditions,
        "rules" to rules.map { jsonBody("type" to it.type, "parameters" to it.parameters) },
    )

    companion object {
        fun new(target: RulesetTarget) = Ruleset(target = target.api, bypassActors = emptyList()).let {
            if (target == RulesetTarget.Push) it else it.withRefs(
                emptyList(), emptyList(),
            ).toggle(RuleType.Deletion, true).toggle(RuleType.ForcePush, true)
        }
    }
}

/** What the user types as `release` followed by a wildcard is `refs/heads/release…` for GitHub. */
internal fun RulesetTarget.toRef(pattern: String): String =
    if (pattern.startsWith("~") || pattern.startsWith("refs/")) pattern else refPrefix + pattern

internal fun RulesetTarget.refTitle(ref: String): String = when (ref) {
    DEFAULT_BRANCH -> "Default branch"
    ALL_REFS -> if (this == RulesetTarget.Tag) "All tags" else "All branches"
    else -> ref.removePrefix(refPrefix)
}

internal const val DEFAULT_BRANCH = "~DEFAULT_BRANCH"
internal const val ALL_REFS = "~ALL"

/** The checks a rule requires. Their apps are only known by number, see [withChecks]. */
internal fun requiredChecks(parameters: JsonObject): List<RequiredCheck> =
    (parameters["required_status_checks"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { check ->
        RequiredCheck(
            (check["context"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (check["integration_id"] as? JsonPrimitive)?.longOrNull,
        )
    }

data class RequiredCheck(val context: String, val integrationId: Long?)

internal fun Ruleset.withChecks(checks: List<RequiredCheck>): Ruleset = withParameter(
    RuleType.StatusChecks, "required_status_checks",
    checks.map { jsonBody("context" to it.context, "integration_id" to it.integrationId) },
)

internal fun StatusCheck.toRequired() = RequiredCheck(context, app?.databaseId)

internal fun JsonObject?.flag(name: String): Boolean = (this?.get(name) as? JsonPrimitive)?.booleanOrNull ?: false

internal fun JsonObject?.number(name: String): Int = (this?.get(name) as? JsonPrimitive)?.intOrNull ?: 0

internal fun JsonObject?.text(name: String): String = (this?.get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()

internal fun JsonElement?.strings(): List<String> =
    (this as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
