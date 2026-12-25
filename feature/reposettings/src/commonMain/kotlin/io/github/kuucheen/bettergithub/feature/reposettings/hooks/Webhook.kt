package io.github.kuucheen.bettergithub.feature.reposettings.hooks

import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class HookConfig(
    val url: String = "", val contentType: String = "form", val insecureSsl: JsonPrimitive? = null, val secret: String? = null,
)

@Serializable
data class HookResponse(val code: Int? = null, val message: String? = null)

@Serializable
data class Webhook(
    val id: Long,
    val active: Boolean,
    val events: List<String>,
    val config: HookConfig,
    val lastResponse: HookResponse? = null,
)

/** The form of a webhook. [secret] is only filled in to set a new one, as GitHub never shows the current one. */
data class WebhookDraft(
    val url: String = "",
    val contentType: String = "json",
    val verifiesSsl: Boolean = true,
    val secret: String = "",
    val hasSecret: Boolean = false,
    val events: Set<String> = setOf(PUSH),
    val active: Boolean = true,
) {
    /** Whether deliveries should be signed with a secret, be it the one that is there or a new one. */
    val isSigned: Boolean get() = hasSecret || secret.isNotEmpty()

    val canSave: Boolean get() = (url.startsWith(
        "https://",
    ) || url.startsWith("http://")) && url.length > "https://".length && events.isNotEmpty()

    fun toCreateBody(): JsonObject = jsonBody("name" to "web", "active" to active, "events" to events, "config" to configSince(null))

    /** What to send for the general settings, or null if they are the same as in [old]. */
    fun hookSince(old: WebhookDraft): JsonObject? =
        if (events == old.events && active == old.active) null else jsonBody("active" to active, "events" to events)

    /**
     * Only what changed. This has to go to the address of the configuration, because GitHub removes the secret when
     * it is missing from a configuration sent together with the rest of the webhook.
     */
    fun configSince(old: WebhookDraft?): JsonObject = jsonBody(
        "url" to url.takeIf { it != old?.url },
        "content_type" to contentType.takeIf { it != old?.contentType },
        "insecure_ssl" to (if (verifiesSsl) "0" else "1").takeIf { verifiesSsl != old?.verifiesSsl },
        "secret" to secret.ifEmpty { null },
    )

    companion object {
        const val PUSH = "push"
        const val ALL_EVENTS = "*"
    }
}

internal fun Webhook.toDraft() = WebhookDraft(
    url = config.url,
    contentType = config.contentType,
    verifiesSsl = config.insecureSsl?.content != "1",
    hasSecret = config.secret != null,
    events = events.toSet(),
    active = active,
)

/** Every event a repository can send, by its name in the API. */
internal val webhookEvents = listOf(
    "branch_protection_configuration", "branch_protection_rule", "check_run", "check_suite", "code_scanning_alert", "commit_comment",
    "create",
    "custom_property_values", "delete", "dependabot_alert", "deploy_key", "deployment", "deployment_status", "discussion",
    "discussion_comment",
    "fork", "gollum", "issue_comment", "issue_dependencies", "issues", "label", "member", "meta", "milestone", "package", "page_build",
    "public",
    "pull_request", "pull_request_review", "pull_request_review_comment", "pull_request_review_thread", WebhookDraft.PUSH,
    "registry_package",
    "release", "repository", "repository_advisory", "repository_import", "repository_ruleset", "secret_scanning_alert",
    "secret_scanning_alert_location", "secret_scanning_scan", "security_and_analysis", "star", "status", "sub_issues", "team_add", "watch",
    "workflow_job", "workflow_run",
)

/** The events that github.com calls something else than their name. */
private val eventTitles = mapOf(
    "create" to "Branch or tag creation", "delete" to "Branch or tag deletion", "gollum" to "Wiki",
    "member" to "Collaborator add, remove, or changed",
    "public" to "Visibility changes", PUSH_EVENT to "Pushes", "watch" to "Watches", "issues" to "Issues",
    "issue_comment" to "Issue comments", "pull_request" to "Pull requests",
    "pull_request_review" to "Pull request reviews", "release" to "Releases", "deployment" to "Deployments", "discussion" to "Discussions",
    "workflow_run" to "Workflow runs", "workflow_job" to "Workflow jobs", "check_run" to "Check runs", "package" to "Packages",
    "star" to "Stars", "fork" to "Forks", "status" to "Statuses",
)

private const val PUSH_EVENT = WebhookDraft.PUSH

internal fun eventTitle(name: String): String = eventTitles[name] ?: name.replace('_', ' ').replaceFirstChar(Char::uppercase)

@Serializable
data class Delivery(
    val id: Long,
    val guid: String,
    val deliveredAt: Instant,
    val redelivery: Boolean = false,
    val duration: Double = 0.0,
    val status: String = "",
    val statusCode: Int = 0,
    val event: String,
    val action: String? = null,
) {
    val succeeded: Boolean get() = statusCode in 200..399
    val title: String get() = if (action == null) event else "$event.$action"
}

@Serializable
data class DeliveryMessage(val headers: JsonObject? = null, val payload: JsonElement? = null)

@Serializable
data class DeliveryDetails(
    val id: Long,
    val event: String,
    val action: String? = null,
    val url: String? = null,
    val statusCode: Int = 0,
    val status: String = "",
    val duration: Double = 0.0,
    val deliveredAt: Instant,
    val request: DeliveryMessage = DeliveryMessage(),
    val response: DeliveryMessage = DeliveryMessage(),
) {
    val succeeded: Boolean get() = statusCode in 200..399
}
