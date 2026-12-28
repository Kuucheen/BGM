package io.github.kuucheen.bettergithub.feature.actions.job

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.Step
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.log.FoldedLog
import io.github.kuucheen.bettergithub.feature.actions.log.LogMatch
import io.github.kuucheen.bettergithub.feature.actions.log.LogSection
import io.github.kuucheen.bettergithub.feature.actions.log.LogText
import io.github.kuucheen.bettergithub.feature.actions.log.findInLogs
import io.github.kuucheen.bettergithub.feature.actions.log.splitIntoSteps
import io.github.kuucheen.bettergithub.feature.actions.shared.RunRestarts
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What is known about the output of a job. [steps] and [problems] have the numbers of the steps as keys. */
data class JobLog(
    val steps: Map<Int, FoldedLog> = emptyMap(),
    val problems: Map<Int, String> = emptyMap(),
    /** The whole log, once the job is done. */
    val text: LogText? = null,
    /** Why there is no log at all. */
    val problem: String? = null,
) {
    /** Step and line of the first error. */
    val firstError: Pair<Int, Int>? by lazy {
        steps.entries.sortedBy { it.key }.firstNotNullOfOrNull { (step, log) -> log.firstError?.let { step to it } }
    }
}

data class LogSearchState(val query: String, val matches: List<LogMatch>? = null, val current: Int = 0) {
    val match: LogMatch? get() = matches?.getOrNull(current)
}

class JobModel(
    repo: RepoId,
    private val runId: Long,
    private val jobId: Long,
    github: GitHubClient,
    settings: AppSettings,
    private val files: FileActions,
    private val restarts: RunRestarts,
) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    val job: Loader<Job> = loader { api.job(jobId) }
    val run: Loader<WorkflowRun> = loader { api.run(runId, null) }

    private val _log = MutableStateFlow(JobLog())
    val log: StateFlow<JobLog> = _log.asStateFlow()

    /** Numbers of the steps whose output is shown. */
    var openSteps by mutableStateOf(emptySet<Int>())
        private set

    val wrapLines = settings.boolean("log_wrap_lines", true)
    val showTimestamps = settings.boolean("log_show_timestamps", false)

    /** Null while nobody is searching. */
    private val _search = MutableStateFlow<LogSearchState?>(null)
    val search: StateFlow<LogSearchState?> = _search.asStateFlow()

    private var searching: kotlinx.coroutines.Job? = null

    /** Looks for progress. Problems are not shown, because there will be a next time. */
    suspend fun poll(): Boolean {
        return try {
            val latest = api.job(jobId).last().value
            job.update { latest }
            // The run can be over with its last job, and only then jobs can be repeated.
            if (latest.state.isFinished) run.refresh()
            true
        } catch (_: GitHubException) {
            false
        }
    }

    /** Loads the output of all steps, which is available once [job] is done. */
    fun loadLog(job: Job) = action("log") {
        if (_log.value.text != null) return@action
        _log.update { it.copy(problem = null) }
        job.steps.firstOrNull { it.state.isFailure }?.let { open(it.number) }
        try {
            val bytes = downloadLog(job)
            _log.value = withContext(Dispatchers.Default) {
                val text = LogText.parse(bytes)
                JobLog(splitIntoSteps(text, job.steps).mapValues { FoldedLog(it.value) }, text = text)
            }
        } catch (_: GitHubException.NotFound) {
            _log.update { it.copy(problem = "The logs for this run have expired and are no longer available.") }
        } catch (e: GitHubException) {
            _log.update { it.copy(problem = e.message) }
        }
    }

    /** GitHub takes some seconds to put the log together after a job has finished. */
    private suspend fun downloadLog(job: Job): ByteArray {
        repeat(5) {
            try {
                return api.jobLog(jobId)
            } catch (e: GitHubException.NotFound) {
                val age = job.completedAt?.let { Clock.System.now() - it }
                if (age == null || age > 2.minutes) throw e
                delay(3.seconds)
            }
        }
        return api.jobLog(jobId)
    }

    fun open(step: Int) {
        openSteps += step
    }

    fun toggle(step: Step) {
        if (step.number in openSteps) {
            openSteps -= step.number
        } else {
            open(step.number)
            if (_log.value.text == null && step.number !in _log.value.steps) loadStep(step)
        }
    }

    /** While a job is running there is only the output of single steps, and only when they are done. */
    private fun loadStep(step: Step) {
        if (!step.state.isFinished) return
        action("step:${step.number}") {
            try {
                val bytes = api.stepLog(jobId, step.number)
                val section = withContext(Dispatchers.Default) { LogSection(LogText.parse(bytes)) }
                _log.update { it.copy(steps = it.steps + (step.number to FoldedLog(section)), problems = it.problems - step.number) }
            } catch (e: GitHubException) {
                val problem = if (e is GitHubException.NotFound) "GitHub has no output of this step yet." else e.message
                _log.update { it.copy(problems = it.problems + (step.number to problem)) }
            }
        }
    }

    fun search(query: String) {
        searching?.cancel()
        _search.value = LogSearchState(query, matches = if (query.isEmpty()) emptyList() else null)
        if (query.isEmpty()) return
        searching = viewModelScope.launch {
            delay(200.milliseconds)
            val matches = findInLogs(_log.value.steps.mapValues { it.value.section }, query)
            _search.value = LogSearchState(query, matches)
        }
    }

    fun stopSearch() {
        searching?.cancel()
        _search.value = null
    }

    /** Goes to the next match, or to the previous one with a negative [step]. */
    fun moveSearch(step: Int) = _search.update { state ->
        val count = state?.matches?.size ?: 0
        if (state == null || count == 0) state else state.copy(current = (state.current + step).mod(count))
    }

    fun rerun(debug: Boolean, onDone: () -> Unit) = action("rerun") {
        val attempt = api.nextAttempt(runId)
        api.rerunJob(jobId, debug)
        restarts.notify(runId, attempt)
        showMessage("Re-running the job")
        onDone()
    }

    fun download(job: Job) {
        val text = _log.value.text ?: return
        action("download") { showMessage(files.save(text.bytes(0 until text.lineCount), "${job.name.toFileName()}.txt", "text/plain")) }
    }
}

private fun String.toFileName(): String = map { if (it.isLetterOrDigit() || it in "-_.") it else '_' }.joinToString("").trim('_').take(80)
