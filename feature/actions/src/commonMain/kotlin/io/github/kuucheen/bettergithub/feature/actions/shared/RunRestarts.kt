package io.github.kuucheen.bettergithub.feature.actions.shared

import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.after
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update

/**
 * Tells all screens which runs were started again in the app. For some seconds after that GitHub still reports the attempt
 * before, which looks as if the run was over.
 */
class RunRestarts {
    /** The newest attempts by the ID of their run. */
    private val attempts = MutableStateFlow(emptyMap<Long, Int>())

    fun notify(runId: Long, attempt: Int) = attempts.update { it + (runId to attempt) }

    fun of(runId: Long): Flow<Int> = attempts.mapNotNull { it[runId] }.distinctUntilChanged()

    /** [run] as GitHub will soon report it. */
    fun apply(run: WorkflowRun): WorkflowRun {
        val attempt = attempts.value[run.id] ?: return run
        return if (run.runAttempt < attempt) run.after(RunCommand.RerunAll).copy(runAttempt = attempt) else run
    }
}
