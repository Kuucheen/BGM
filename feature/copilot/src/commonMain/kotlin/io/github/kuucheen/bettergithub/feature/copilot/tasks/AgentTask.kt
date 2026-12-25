package io.github.kuucheen.bettergithub.feature.copilot.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.copilot.shared.Directory
import io.github.kuucheen.bettergithub.feature.copilot.shared.IdReference
import io.github.kuucheen.bettergithub.feature.copilot.shared.Person
import io.github.kuucheen.bettergithub.feature.copilot.shared.PullInfo
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** State of a task and of each of its sessions, in the words of github.com. */
@Serializable
internal enum class TaskState(val title: String, val isActive: Boolean = false) {
    @SerialName("queued") Queued("Queued", isActive = true),
    @SerialName("in_progress") InProgress("In progress", isActive = true),
    @SerialName("waiting_for_user") WaitingForUser("Waiting for you"),
    @SerialName("idle") Idle("Idle"),
    @SerialName("completed") Completed("Completed"),
    @SerialName("failed") Failed("Failed"),
    @SerialName("timed_out") TimedOut("Timed out"),
    @SerialName("cancelled") Cancelled("Cancelled"),
    Unknown("Unknown"),
}

@Immutable
internal class TaskStateStyle(val icon: ImageVector, val foreground: Color, val background: Color)

@Composable
internal fun TaskState.style(): TaskStateStyle {
    val fg = PrimerTheme.colors.foreground
    val bg = PrimerTheme.colors.background
    return when (this) {
        TaskState.Queued -> TaskStateStyle(Octicons.Clock16, fg.attention, bg.attentionEmphasis)
        TaskState.InProgress -> TaskStateStyle(Octicons.DotFill16, fg.attention, bg.attentionEmphasis)
        TaskState.WaitingForUser -> TaskStateStyle(Octicons.CommentDiscussion16, fg.accent, bg.accentEmphasis)
        TaskState.Completed -> TaskStateStyle(Octicons.CheckCircleFill16, fg.success, bg.successEmphasis)
        TaskState.Failed -> TaskStateStyle(Octicons.XCircleFill16, fg.danger, bg.dangerEmphasis)
        TaskState.TimedOut -> TaskStateStyle(Octicons.Stopwatch16, fg.danger, bg.dangerEmphasis)
        TaskState.Cancelled -> TaskStateStyle(Octicons.Skip16, fg.muted, bg.neutralEmphasis)
        TaskState.Idle, TaskState.Unknown -> TaskStateStyle(Octicons.Circle16, fg.muted, bg.neutralEmphasis)
    }
}

@Serializable
internal data class TaskResponse(
    val id: String,
    val htmlUrl: String? = null,
    val name: String? = null,
    val creator: IdReference? = null,
    val creatorType: String? = null,
    val repository: IdReference? = null,
    val state: TaskState = TaskState.Unknown,
    val sessionCount: Int = 0,
    val artifacts: List<Artifact> = emptyList(),
    val archivedAt: Instant? = null,
    val updatedAt: Instant? = null,
    val createdAt: Instant,
    val customAgent: CustomAgent? = null,
    val sessions: List<Session> = emptyList(),
) {
    /** Pull requests carry [ArtifactData.globalId], branches the names of their refs. */
    @Serializable
    data class Artifact(val type: String, val data: ArtifactData = ArtifactData())

    @Serializable
    data class ArtifactData(val globalId: String? = null, val headRef: String? = null, val baseRef: String? = null)

    @Serializable
    data class CustomAgent(val id: String? = null)

    @Serializable
    data class Session(
        val id: String,
        val name: String? = null,
        val state: TaskState = TaskState.Unknown,
        val createdAt: Instant,
        val completedAt: Instant? = null,
        val prompt: String? = null,
        val headRef: String? = null,
        val baseRef: String? = null,
        val model: String? = null,
        val usage: Usage? = null,
        val error: Failure? = null,
    )

    @Serializable
    data class Usage(val type: String, val amount: Double)

    @Serializable
    data class Failure(val message: String? = null)
}

@Immutable
internal data class AgentTask(
    val id: String,
    val title: String,
    val state: TaskState,
    val repo: RepoId?,
    val creator: Person?,
    val pull: PullInfo?,
    val branch: String?,
    val baseBranch: String?,
    val customAgent: String?,
    val sessionCount: Int,
    val isArchived: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
    val url: String?,
    val sessions: List<AgentSession>,
)

@Immutable
internal data class AgentSession(
    val id: String,
    val title: String,
    val state: TaskState,
    val prompt: String?,
    val model: String?,
    val usage: String?,
    val error: String?,
    val startedAt: Instant,
    /** Null while it is still running. */
    val duration: Duration?,
)

/** Turns answers of the API into what the screens show, with names in place of ids. */
internal suspend fun Directory.describe(tasks: List<TaskResponse>): List<AgentTask> = coroutineScope {
    val repositories = async { repositories(tasks.mapNotNull { it.repository?.id }.toSet()) }
    val people = async { people(tasks.filter { it.creatorType != "organization" }.mapNotNull { it.creator?.id }.toSet()) }
    val pulls = async { pulls(tasks.mapNotNull { it.pullId }.toSet()) }
    tasks.map { it.toTask(repositories.await()[it.repository?.id], people.await()[it.creator?.id], pulls.await()[it.pullId]) }
}

private val TaskResponse.pullId: String? get() = artifacts.firstOrNull { it.type == "pull" }?.data?.globalId

private fun TaskResponse.toTask(repo: RepoId?, creator: Person?, pull: PullInfo?): AgentTask {
    val newestFirst = sessions.sortedByDescending { it.createdAt }
    val branch = artifacts.firstOrNull { it.type == "branch" }?.data
    return AgentTask(
        id = id,
        title = title(),
        state = state,
        repo = repo ?: pull?.repo,
        creator = creator,
        pull = pull,
        branch = pull?.head ?: branch?.headRef ?: newestFirst.firstNotNullOfOrNull { it.headRef },
        baseBranch = pull?.base ?: branch?.baseRef ?: newestFirst.firstNotNullOfOrNull { it.baseRef },
        customAgent = customAgent?.id,
        sessionCount = maxOf(sessionCount, sessions.size),
        isArchived = archivedAt != null,
        createdAt = createdAt,
        updatedAt = updatedAt ?: createdAt,
        url = htmlUrl,
        sessions = newestFirst.map { it.toSession() },
    )
}

private fun TaskResponse.title(): String =
    name?.ifBlank { null } ?: sessions.minByOrNull { it.createdAt }?.prompt?.firstLine() ?: "Untitled task"

private fun String.firstLine(): String? = lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }

private fun TaskResponse.Session.toSession() = AgentSession(
    id = id,
    title = name?.ifBlank { null } ?: prompt?.firstLine() ?: "Session",
    state = state,
    prompt = prompt?.trim()?.ifEmpty { null },
    model = model?.ifBlank { null },
    usage = usage?.describe(),
    error = error?.message?.ifBlank { null },
    startedAt = createdAt,
    duration = completedAt?.let { it - createdAt }?.takeIf { it.isPositive() },
)

private const val NANO = 1_000_000_000.0

/** AI credits are reported in billionths. */
internal fun TaskResponse.Usage.describe(): String {
    val isCredits = type == "ai_credits"
    val hundredths = ((if (isCredits) amount / NANO else amount) * 100).roundToLong()
    val number = "${hundredths / 100}" + when (val rest = hundredths % 100) {
        0L -> ""
        else -> "." + "$rest".padStart(2, '0').trimEnd('0')
    }
    val unit = if (isCredits) "AI credit" else "premium request"
    return if (hundredths == 100L) "$number $unit" else "$number ${unit}s"
}
