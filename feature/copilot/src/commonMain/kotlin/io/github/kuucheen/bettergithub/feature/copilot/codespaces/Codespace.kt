package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** [isChanging] marks states that end by themselves, usually within a minute. */
@Serializable
internal enum class CodespaceState(val title: String, val isChanging: Boolean = false) {
    Unknown("Unknown"),
    Created("Created", isChanging = true),
    Queued("Queued", isChanging = true),
    Provisioning("Setting up", isChanging = true),
    Available("Active"),
    Awaiting("Waiting", isChanging = true),
    Unavailable("Unavailable"),
    Deleted("Deleted"),
    Moved("Moved"),
    Shutdown("Stopped"),
    Archived("Archived"),
    Starting("Starting", isChanging = true),
    ShuttingDown("Stopping", isChanging = true),
    Failed("Failed"),
    Exporting("Exporting", isChanging = true),
    Updating("Updating", isChanging = true),
    Rebuilding("Rebuilding", isChanging = true),
}

@Immutable
@Serializable
internal data class Machine(
    val name: String,
    /** Names cores, memory and storage, for example "4 cores, 16 GB RAM, 32 GB storage". */
    val displayName: String,
    val prebuildAvailability: String? = null,
) {
    val hasPrebuild: Boolean get() = prebuildAvailability == "ready"
}

@Immutable
@Serializable
internal data class Codespace(
    val name: String,
    val displayName: String? = null,
    val owner: Owner,
    val billableOwner: Owner? = null,
    /** Null for a codespace that was made from a template and not published yet. */
    val repository: Repository? = null,
    val machine: Machine? = null,
    val devcontainerPath: String? = null,
    val prebuild: Boolean = false,
    val createdAt: Instant,
    val lastUsedAt: Instant? = null,
    val state: CodespaceState = CodespaceState.Unknown,
    val gitStatus: GitStatus = GitStatus(),
    val location: String? = null,
    val idleTimeoutMinutes: Int? = null,
    val webUrl: String? = null,
    val pendingOperation: Boolean = false,
    val pendingOperationDisabledReason: String? = null,
    val idleTimeoutNotice: String? = null,
    val retentionExpiresAt: Instant? = null,
    val lastKnownStopNotice: String? = null,
) {
    @Serializable
    data class Owner(val login: String, val avatarUrl: String? = null)

    @Serializable
    data class Repository(val id: Long, val fullName: String)

    @Serializable
    data class GitStatus(
        val ahead: Int = 0,
        val behind: Int = 0,
        /** Like [hasUncommittedChanges] null when GitHub doesn't know. */
        val hasUnpushedChanges: Boolean? = null,
        val hasUncommittedChanges: Boolean? = null,
        val ref: String? = null,
    )

    val title: String get() = displayName?.ifBlank { null } ?: name
    val repo: RepoId? get() = repository?.let { RepoId.parse(it.fullName) }
    val isChanging: Boolean get() = state.isChanging || pendingOperation
    val canStart: Boolean get() = !pendingOperation && state == CodespaceState.Shutdown
    val canStop: Boolean get() = !pendingOperation && state == CodespaceState.Available
    val hasUnsavedWork: Boolean get() = gitStatus.hasUncommittedChanges == true || gitStatus.hasUnpushedChanges == true

    /** What of the work would be lost with this codespace, in words. */
    val changes: String?
        get() = when {
            gitStatus.hasUncommittedChanges == true && gitStatus.hasUnpushedChanges == true -> "Uncommitted and unpushed changes"
            gitStatus.hasUncommittedChanges == true -> "Uncommitted changes"
            gitStatus.hasUnpushedChanges == true -> "Unpushed changes"
            else -> null
        }

    /** What deleting it means for the work in it. */
    val deletionWarning: String
        get() {
            val changes = changes
            return when {
                changes != null -> "It has ${changes.lowercase()}, which will be lost."
                repository == null -> "It was never published to a repository, so everything in it will be lost."
                gitStatus.hasUncommittedChanges == false && gitStatus.hasUnpushedChanges == false ->
                    "Everything in it is pushed to the repository."
                else -> "Changes that were not pushed will be lost."
            }
        }
}

/** Where GitHub keeps a codespace. The values are what `geo` accepts when creating one. */
internal enum class Region(val title: String, val geo: String) {
    EuropeWest("Europe West", "EuropeWest"),
    SoutheastAsia("Southeast Asia", "SoutheastAsia"),
    UsEast("US East", "UsEast"),
    UsWest("US West", "UsWest"),
}

/** The name of a location in answers, which uses different names than [Region]. */
internal fun locationTitle(location: String): String = when (location) {
    "EastUs" -> Region.UsEast.title
    "WestUs2" -> Region.UsWest.title
    "WestEurope" -> Region.EuropeWest.title
    "SouthEastAsia" -> Region.SoutheastAsia.title
    else -> location
}

@Immutable
internal data class NewCodespace(
    val repo: RepoId? = null,
    /** Null stands for the default branch. */
    val branch: String? = null,
    /** Null uses the configuration GitHub finds by itself. */
    val devcontainer: String? = null,
    val machine: String? = null,
    /** Null lets GitHub choose the closest one. */
    val region: Region? = null,
    /** Null for the setting of the account. */
    val idleTimeoutMinutes: Int? = null,
    val retentionDays: Int? = null,
    val name: String = "",
) {
    /** [withoutPermissions] gives up on access to other repositories that the dev container asks for. */
    fun body(withoutPermissions: Boolean = false): JsonObject = jsonBody(
        "ref" to branch,
        "devcontainer_path" to devcontainer,
        "machine" to machine,
        "geo" to region?.geo,
        "idle_timeout_minutes" to idleTimeoutMinutes,
        "retention_period_minutes" to retentionDays?.let { it * MINUTES_PER_DAY },
        "display_name" to name.trim().ifEmpty { null },
        "multi_repo_permissions_opt_out" to true.takeIf { withoutPermissions },
    )

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}

@Serializable
internal data class DevContainer(val path: String, val name: String? = null, val displayName: String? = null) {
    val title: String get() = displayName?.ifBlank { null } ?: name?.ifBlank { null } ?: path
}

@Serializable
internal data class CodespaceExport(
    val state: String? = null,
    val branch: String? = null,
    val id: String? = null,
) {
    val isRunning: Boolean get() = state == "in_progress" || state == "queued" || state == null
    val succeeded: Boolean get() = state == "succeeded"
}

@Serializable
internal data class CodespaceSecret(val name: String, val updatedAt: Instant, val visibility: Visibility = Visibility.Selected) {
    @Serializable
    enum class Visibility(val title: String) {
        @SerialName("all") All("All repositories"),
        @SerialName("private") Private("Private repositories"),
        @SerialName("selected") Selected("Selected repositories"),
    }
}
