package io.github.kuucheen.bettergithub.feature.actions.api

/** Combines GitHub's `status` and `conclusion` of runs, jobs and steps. [verb] continues a sentence: `failed 3 days ago`. */
enum class RunState(val title: String, val verb: String) {
    Success("Success", "succeeded"),
    Failure("Failure", "failed"),
    StartupFailure("Startup failure", "failed to start"),
    TimedOut("Timed out", "timed out"),
    Cancelled("Cancelled", "cancelled"),
    Skipped("Skipped", "skipped"),
    Neutral("Neutral", "completed"),
    Stale("Stale", "went stale"),

    /** Runs for first-time contributors wait for a maintainer. GitHub reports them as completed. */
    ActionRequired("Action required", "needs approval"),
    InProgress("In progress", "started"),
    Queued("Queued", "queued"),

    /** Waits for the review of a deployment or another protection rule. */
    Waiting("Waiting", "waiting"),

    /** Held back by a concurrency group. */
    Pending("Pending", "pending"),
    ;

    val isFinished: Boolean get() = ordinal <= ActionRequired.ordinal
    val isFailure: Boolean get() = this == Failure || this == StartupFailure || this == TimedOut

    companion object {
        fun of(status: String?, conclusion: String?): RunState = when (status) {
            "completed", null -> ofConclusion(conclusion)
            "in_progress" -> InProgress
            "waiting" -> Waiting
            "pending" -> Pending
            "action_required" -> ActionRequired
            else -> Queued
        }

        private fun ofConclusion(conclusion: String?) = when (conclusion) {
            "success" -> Success
            "failure" -> Failure
            "startup_failure" -> StartupFailure
            "timed_out" -> TimedOut
            "cancelled" -> Cancelled
            "skipped" -> Skipped
            "stale" -> Stale
            "action_required" -> ActionRequired
            else -> Neutral
        }

        /** What a group of jobs looks like as a whole: anything still going on comes first, then the worst result. */
        fun combine(states: Collection<RunState>): RunState {
            val order = listOf(
                InProgress, Failure, StartupFailure, TimedOut, ActionRequired, Waiting, Queued, Pending, Cancelled, Stale, Success, Neutral,
                Skipped,
            )
            return order.firstOrNull { it in states } ?: Neutral
        }
    }
}
