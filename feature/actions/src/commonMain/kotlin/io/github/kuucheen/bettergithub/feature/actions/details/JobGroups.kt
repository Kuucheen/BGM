package io.github.kuucheen.bettergithub.feature.actions.details

import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunState

/** A job with its name inside of a group, such as `ubuntu, 22` for `test (ubuntu, 22)`. */
data class JobEntry(val job: Job, val label: String)

/** Jobs that come from the same matrix or reusable workflow. All others are alone in their group. */
data class JobGroup(val title: String, val entries: List<JobEntry>) {
    val isSingle: Boolean get() = entries.size == 1
    val state: RunState get() = RunState.combine(entries.map { it.job.state })
    val finished: Int get() = entries.count { it.job.state.isFinished }
}

private val MATRIX_NAME = Regex("""(.+?) \((.+)\)""")
private const val REUSABLE_SEPARATOR = " / "

/** GitHub's API doesn't say which jobs belong together, but their names do: `test (ubuntu, 22)` and `caller / called`. */
fun groupJobs(jobs: List<Job>): List<JobGroup> = jobs.map { it to nameParts(it.name) }
    .groupBy { (_, parts) -> parts.first }
    .map { (title, members) ->
        val single = members.singleOrNull()?.first
        if (single != null) {
            JobGroup(single.name, listOf(JobEntry(single, single.name)))
        } else {
            JobGroup(title, members.map { (job, parts) -> JobEntry(job, parts.second) })
        }
    }

private fun nameParts(name: String): Pair<String, String> {
    if (REUSABLE_SEPARATOR in name) return name.substringBefore(REUSABLE_SEPARATOR) to name.substringAfter(REUSABLE_SEPARATOR)
    val match = MATRIX_NAME.matchEntire(name) ?: return name to name
    return match.groupValues[1] to match.groupValues[2]
}

/** What a job is doing, or where it went wrong. */
fun Job.currentStep(): String? = when {
    state.isFailure -> steps.firstOrNull { it.state.isFailure }?.let { "Failed at “${it.name}”" }
    state == RunState.InProgress -> steps.lastOrNull { it.state == RunState.InProgress }?.name
    else -> null
}
