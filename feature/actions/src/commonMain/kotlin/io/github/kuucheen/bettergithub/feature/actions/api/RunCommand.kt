package io.github.kuucheen.bettergithub.feature.actions.api

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.json.add

/** What people with write access can do with a run. [question] asks for confirmation. */
enum class RunCommand(val title: String, val question: String, val done: String, val isDestructive: Boolean = false) {
    Approve(
        "Approve and run",
        "This runs the workflow with the changes from a fork. Check that they don't do anything harmful first.",
        "Workflow approved",
    ),
    RerunAll("Re-run all jobs", "This starts a new attempt with all jobs of the workflow.", "Re-running all jobs"),
    RerunFailed(
        "Re-run failed jobs", "This starts a new attempt with the failed jobs and all jobs that depend on them.", "Re-running failed jobs",
    ),
    Cancel("Cancel workflow", "Jobs that haven't finished yet will be stopped.", "Cancelling the workflow", isDestructive = true),
    ForceCancel(
        "Force cancel workflow",
        "This also stops jobs that would normally continue after a cancellation, such as cleaning up. " +
            "Use it when a workflow doesn't respond to being cancelled.",
        "Cancelling the workflow",
        isDestructive = true,
    ),
    DeleteLogs("Delete all logs", "The logs of all jobs will be gone forever.", "Logs deleted", isDestructive = true),
    Delete(
        "Delete workflow run", "The run, its logs and its artifacts will be gone forever.", "Workflow run deleted", isDestructive = true,
    ),
    ;

    val isRerun: Boolean get() = this == RerunAll || this == RerunFailed
}

/** What can be done with a run in its current state, provided the user has write access. */
fun WorkflowRun.commands(now: Instant = Clock.System.now()): List<RunCommand> = buildList {
    if (state == RunState.ActionRequired) add(RunCommand.Approve)
    if (isActive) {
        add(RunCommand.Cancel)
        add(RunCommand.ForceCancel)
        return@buildList
    }
    if (state != RunState.ActionRequired && canRerun(now)) {
        add(RunCommand.RerunAll)
        if (state.isFailure || state == RunState.Cancelled) add(RunCommand.RerunFailed)
    }
    add(RunCommand.DeleteLogs)
    add(RunCommand.Delete)
}

/** How a run looks right after [command], until GitHub reports what has become of it. */
fun WorkflowRun.after(command: RunCommand, now: Instant = Clock.System.now()): WorkflowRun = when {
    command.isRerun -> copy(status = "queued", conclusion = null, runAttempt = runAttempt + 1, runStartedAt = now)
    command == RunCommand.Approve -> copy(status = "queued", conclusion = null)
    else -> this
}
