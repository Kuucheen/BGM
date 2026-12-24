package io.github.kuucheen.bettergithub.feature.pulls.checks

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckConclusionState
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckStatusState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** A check run or commit status on the last commit of a pull request. */
@Immutable
data class Check(
    val id: String,
    val name: String,
    val state: CheckState,
    val description: String?,
    val isRequired: Boolean,
    val group: CheckGroupKey,
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
    val detailsUrl: String? = null,
    val annotations: Int = 0,
    /** The numeric id of a check run; null for commit statuses. For GitHub Actions this is also the id of the job. */
    val checkRunId: Long? = null,
) {
    val isRunning: Boolean get() = state == CheckState.Pending || state == CheckState.Queued

    fun duration(now: Instant = Clock.System.now()): Duration? {
        val start = startedAt ?: return null
        return when {
            completedAt != null -> (completedAt - start).takeIf { it.isPositive() }
            state == CheckState.Pending -> now - start
            else -> null
        }
    }
}

/** What checks are grouped by: a workflow of GitHub Actions, another app, or plain commit statuses. */
@Immutable
data class CheckGroupKey(
    val title: String,
    val event: String? = null,
    val logoUrl: String? = null,
    val suiteId: String? = null,
    /** Set for GitHub Actions. */
    val workflowRunId: Long? = null,
)

@Immutable
data class CheckGroup(val key: CheckGroupKey, val checks: List<Check>) {
    val state: CheckState get() = checks.minBy { it.state.urgency }.state
}

/** Failures come first and successes last, as in the merge box of github.com. */
private val CheckState.urgency: Int
    get() = when (this) {
        CheckState.Failure -> 0
        CheckState.ActionRequired -> 1
        CheckState.Cancelled -> 2
        CheckState.Pending -> 3
        CheckState.Queued -> 4
        CheckState.Success -> 5
        CheckState.Neutral -> 6
        CheckState.Skipped -> 7
    }

fun List<Check>.byUrgency(): List<Check> = sortedWith(compareBy({ it.state.urgency }, { !it.isRequired }, { it.name.lowercase() }))

fun List<Check>.grouped(): List<CheckGroup> = groupBy { it.group }
    .map { (key, checks) -> CheckGroup(key, checks.byUrgency()) }
    .sortedWith(compareBy({ it.state.urgency }, { it.key.title.lowercase() }))

fun checkState(status: CheckStatusState, conclusion: CheckConclusionState?): CheckState = when (status) {
    CheckStatusState.IN_PROGRESS -> CheckState.Pending
    CheckStatusState.COMPLETED -> when (conclusion) {
        CheckConclusionState.SUCCESS -> CheckState.Success
        CheckConclusionState.FAILURE, CheckConclusionState.TIMED_OUT, CheckConclusionState.STARTUP_FAILURE -> CheckState.Failure
        CheckConclusionState.CANCELLED, CheckConclusionState.STALE -> CheckState.Cancelled
        CheckConclusionState.SKIPPED -> CheckState.Skipped
        CheckConclusionState.ACTION_REQUIRED -> CheckState.ActionRequired
        else -> CheckState.Neutral
    }
    else -> CheckState.Queued
}

/** The headline of all checks together, such as "Some checks were not successful". */
@Immutable
data class CheckSummary(val state: CheckState, val title: String, val description: String)

fun List<Check>.summary(): CheckSummary? {
    if (isEmpty()) return null
    val failing = count { it.state in FAILED }
    val running = count { it.isRunning }
    val (state, title) = when {
        failing == size -> CheckState.Failure to "All checks have failed"
        failing > 0 -> CheckState.Failure to "Some checks were not successful"
        running > 0 -> CheckState.Pending to "Some checks haven't completed yet"
        else -> CheckState.Success to "All checks have passed"
    }
    return CheckSummary(state, title, countsText())
}

/** `1 failing, 2 skipped, 48 successful checks`. */
private fun List<Check>.countsText(): String {
    val counts = COUNTED_STATES.mapNotNull { (state, name) -> count { it.state == state }.takeIf { it > 0 }?.let { it to name } }
    return counts.mapIndexed { index, (count, name) ->
        if (index == counts.lastIndex) plural(count, "$name check") else "$count $name"
    }.joinToString(", ")
}

private val FAILED = setOf(CheckState.Failure, CheckState.Cancelled, CheckState.ActionRequired)

private val COUNTED_STATES = listOf(
    CheckState.Failure to "failing",
    CheckState.Cancelled to "cancelled",
    CheckState.ActionRequired to "action required",
    CheckState.Pending to "in progress",
    CheckState.Queued to "queued",
    CheckState.Neutral to "neutral",
    CheckState.Skipped to "skipped",
    CheckState.Success to "successful",
)

/** Adds an entry for every required check that nobody has reported yet, as github.com does. */
fun List<Check>.withExpected(required: Collection<String>): List<Check> {
    val known = mapTo(mutableSetOf()) { it.name }
    return this + required.distinct().filter { it !in known }.map { name ->
        Check(
            id = "expected:$name",
            name = name,
            state = CheckState.Queued,
            description = "Expected — Waiting for status to be reported",
            isRequired = true,
            group = CheckGroupKey("Expected"),
        )
    }
}
