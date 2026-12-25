package io.github.kuucheen.bettergithub.feature.actions.runs

import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun

/** What started a run, for example `Commit 1a2b3c4 pushed by octocat`. */
fun WorkflowRun.cause(): String {
    val by = actor?.let { " by ${it.login}" }.orEmpty()
    return when (event) {
        "push" -> "Commit ${headSha.take(7)} pushed$by"
        "pull_request", "pull_request_target" -> "Pull request${pullRequests.firstOrNull()?.let { " #${it.number}" }.orEmpty()}$by"
        "workflow_dispatch" -> "Manually run$by"
        "schedule" -> "Scheduled"
        // Workflows of GitHub itself, such as code reviews by Copilot.
        "dynamic" -> "Started$by"
        else -> eventTitle(event) + by
    }
}

/** `pull_request_review` becomes `Pull request review`. */
fun eventTitle(event: String): String = event.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** The events that github.com offers for filtering, most common first. */
val RUN_EVENTS = listOf(
    "push", "pull_request", "pull_request_target", "schedule", "workflow_dispatch", "workflow_run", "merge_group", "release",
    "issues", "issue_comment", "pull_request_review", "pull_request_review_comment", "create", "delete", "deployment",
    "deployment_status", "discussion", "discussion_comment", "dynamic", "fork", "gollum", "label", "milestone", "page_build",
    "public", "registry_package", "repository_dispatch", "status", "watch", "check_run", "check_suite",
)

val RUN_STATUSES = listOf(
    "success", "failure", "in_progress", "queued", "waiting", "pending", "cancelled", "skipped", "timed_out", "action_required",
    "neutral", "stale",
)

/** GitHub uses one parameter for the status of unfinished and the result of finished runs. */
fun statusFilterState(status: String): RunState = when (status) {
    "in_progress", "queued", "waiting", "pending" -> RunState.of(status, null)
    else -> RunState.of("completed", status)
}

/**
 * Adds what is new in [latest], the first page, to runs that are on screen already. For some seconds after a run was started
 * again GitHub still reports the attempt before, which is ignored.
 */
fun mergeRuns(shown: List<WorkflowRun>, latest: List<WorkflowRun>): List<WorkflowRun> {
    val updates = latest.associateBy { it.id }
    val known = shown.mapTo(mutableSetOf()) { it.id }
    return latest.filter { it.id !in known } + shown.map { run -> updates[run.id]?.takeIf { it.runAttempt >= run.runAttempt } ?: run }
}
