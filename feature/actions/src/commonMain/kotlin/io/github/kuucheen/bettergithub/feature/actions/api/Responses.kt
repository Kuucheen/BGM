package io.github.kuucheen.bettergithub.feature.actions.api

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Workflow(val id: Long, val nodeId: String, val name: String, val path: String, val state: String) {
    val title: String get() = name.ifBlank { path.ifBlank { "Deleted workflow" } }
    val fileName: String get() = path.substringAfterLast('/')

    /** Workflows GitHub runs by itself, such as Dependabot updates, have no file in the repository. */
    val hasFile: Boolean get() = path.startsWith(".github/")
    val isActive: Boolean get() = state == "active"
    val isDeleted: Boolean get() = state == "deleted"
}

@Serializable
data class WorkflowPage(val totalCount: Int, val workflows: List<Workflow>)

@Serializable
data class Actor(val login: String, val avatarUrl: String? = null) {
    val isBot: Boolean get() = login.endsWith("[bot]")
}

@Serializable
data class RunPullRequest(val number: Int)

@Serializable
data class HeadCommit(val id: String, val message: String = "", val author: CommitAuthor? = null)

@Serializable
data class CommitAuthor(val name: String? = null)

@Serializable
data class HeadRepository(val name: String, val fullName: String, val owner: Actor)

@Serializable
data class WorkflowRun(
    val id: Long,
    val nodeId: String,
    val name: String? = null,
    val displayTitle: String = "",
    val runNumber: Int,
    val runAttempt: Int = 1,
    val event: String,
    val status: String? = null,
    val conclusion: String? = null,
    val workflowId: Long,
    val path: String = "",
    val headBranch: String? = null,
    val headSha: String,
    val headCommit: HeadCommit? = null,
    val headRepository: HeadRepository? = null,
    val pullRequests: List<RunPullRequest> = emptyList(),
    val actor: Actor? = null,
    val triggeringActor: Actor? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val runStartedAt: Instant? = null,
    val checkSuiteNodeId: String? = null,
) {
    val state: RunState get() = RunState.of(status, conclusion)
    val isActive: Boolean get() = !state.isFinished
    val title: String get() = displayTitle.ifBlank { name.orEmpty() }

    /** Without the `@refs/heads/main` that required workflows of an organization end in. */
    val workflowPath: String get() = path.substringBefore('@')
    val startedAt: Instant get() = runStartedAt ?: createdAt

    fun duration(now: Instant = Clock.System.now()): Duration = (if (isActive) now else updatedAt) - startedAt

    /** GitHub refuses to repeat runs that are older than 30 days. */
    fun canRerun(now: Instant = Clock.System.now()): Boolean = !isActive && now - createdAt < 30.days
}

@Serializable
data class Step(
    val number: Int,
    val name: String,
    val status: String? = null,
    val conclusion: String? = null,
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
) {
    val state: RunState get() = RunState.of(status, conclusion)
}

@Serializable
data class Job(
    val id: Long,
    val runId: Long,
    val nodeId: String,
    val name: String,
    val workflowName: String? = null,
    val status: String? = null,
    val conclusion: String? = null,
    val headSha: String = "",
    val headBranch: String? = null,
    val runAttempt: Int = 1,
    val createdAt: Instant? = null,
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
    val steps: List<Step> = emptyList(),
    val labels: List<String> = emptyList(),
    val runnerName: String? = null,
    val runnerGroupName: String? = null,
) {
    val state: RunState get() = RunState.of(status, conclusion)
}

@Serializable
data class JobPage(val totalCount: Int, val jobs: List<Job>)

/** How long something took, or has been running until [now]. Null when it hasn't started or was skipped. */
fun duration(state: RunState, startedAt: Instant?, completedAt: Instant?, now: Instant = Clock.System.now()): Duration? = when {
    startedAt == null || state == RunState.Skipped -> null
    state.isFinished -> completedAt?.let { it - startedAt }?.coerceAtLeast(Duration.ZERO)
    state == RunState.InProgress -> (now - startedAt).coerceAtLeast(Duration.ZERO)
    else -> null
}

fun Job.duration(now: Instant = Clock.System.now()): Duration? = duration(state, startedAt, completedAt, now)

fun Step.duration(now: Instant = Clock.System.now()): Duration? = duration(state, startedAt, completedAt, now)

@Serializable
data class Artifact(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val archiveDownloadUrl: String,
    val expired: Boolean = false,
    val createdAt: Instant? = null,
    val expiresAt: Instant? = null,
    val digest: String? = null,
)

@Serializable
data class ArtifactPage(val totalCount: Int, val artifacts: List<Artifact>)

@Serializable
data class EnvironmentRef(val id: Long, val name: String)

@Serializable
data class Reviewer(val type: String, val reviewer: ReviewerSubject)

/** A person or a team; [login] is only set for people. */
@Serializable
data class ReviewerSubject(val login: String? = null, val name: String? = null)

@Serializable
data class PendingDeployment(
    val environment: EnvironmentRef,
    val waitTimer: Int = 0,
    val waitTimerStartedAt: Instant? = null,
    val currentUserCanApprove: Boolean = false,
    val reviewers: List<Reviewer> = emptyList(),
)

@Serializable
data class DeploymentReview(
    val state: String,
    val comment: String = "",
    val user: Actor? = null,
    val environments: List<EnvironmentRef> = emptyList(),
)

@Serializable
data class RunUsage(val billable: Map<String, BillableTime> = emptyMap(), val runDurationMs: Long? = null)

@Serializable
data class BillableTime(val totalMs: Long = 0, val jobs: Int = 0)

@Serializable
data class DispatchedRun(val workflowRunId: Long)

@Serializable
data class Environments(val environments: List<EnvironmentRef> = emptyList())

@Serializable
data class ActionsPermissions(val enabled: Boolean)

@Serializable
data class Cache(
    val id: Long,
    val ref: String = "",
    val key: String = "",
    val sizeInBytes: Long = 0,
    val createdAt: Instant? = null,
    val lastAccessedAt: Instant? = null,
) {
    /** `main` for `refs/heads/main` and `#12` for `refs/pull/12/merge`. */
    val refName: String
        get() = when {
            ref.startsWith("refs/pull/") -> "#" + ref.removePrefix("refs/pull/").substringBefore('/')
            else -> ref.removePrefix("refs/heads/").removePrefix("refs/tags/")
        }
    val pullNumber: Int? get() = if (ref.startsWith("refs/pull/")) refName.drop(1).toIntOrNull() else null
}

@Serializable
data class CacheUsage(val activeCachesSizeInBytes: Long, val activeCachesCount: Int)

@Serializable
data class CacheLimit(val maxCacheSizeGb: Int? = null)

@Serializable
data class RunnerLabel(val name: String, val type: String? = null)

@Serializable
data class Runner(
    val id: Long,
    val name: String,
    val os: String = "",
    val status: String = "",
    val busy: Boolean = false,
    val labels: List<RunnerLabel> = emptyList(),
    val ephemeral: Boolean = false,
    val version: String? = null,
) {
    val isOnline: Boolean get() = status == "online"
}

@Serializable
data class RunnerGroup(
    val id: Long,
    val name: String,
    val visibility: String = "",
    val default: Boolean = false,
    val inherited: Boolean = false,
    val restrictedToWorkflows: Boolean = false,
)
