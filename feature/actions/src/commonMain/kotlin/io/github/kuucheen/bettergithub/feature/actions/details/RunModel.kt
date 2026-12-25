package io.github.kuucheen.bettergithub.feature.actions.details

import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.Annotation
import io.github.kuucheen.bettergithub.feature.actions.api.Artifact
import io.github.kuucheen.bettergithub.feature.actions.api.DeploymentReview
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.PendingDeployment
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.RunUsage
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.after
import io.github.kuucheen.bettergithub.feature.actions.workflow.JobDefinition
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.mapNotNull

/** One run. [attempt] is null for the latest one, which can still change. */
class RunModel(
    repo: RepoId,
    private val runId: Long,
    private val attempt: Int?,
    github: GitHubClient,
    private val files: FileActions,
) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    val run: Loader<WorkflowRun> = loader { api.run(runId, attempt) }
    val jobs: Loader<List<Job>> = loader { api.jobs(runId, attempt) }
    val artifacts: Loader<List<Artifact>> = loader { api.artifacts(runId) }

    val annotations: Loader<List<Annotation>> = freshLoader {
        loadedRun().checkSuiteNodeId?.let { api.annotations(it, attempt) }.orEmpty()
    }

    /** The jobs as they are written in the workflow file. Workflows that GitHub runs by itself have none. */
    val definitions: Loader<List<JobDefinition>> = freshLoader {
        val run = loadedRun()
        if (run.workflowPath.startsWith(".github/")) api.workflowFile(run.workflowPath, run.headSha).jobs else emptyList()
    }

    /** Deployments that wait for somebody's approval. */
    val pending: Loader<List<PendingDeployment>> = freshLoader { api.pendingDeployments(runId) }
    val reviews: Loader<List<DeploymentReview>> = freshLoader { api.deploymentReviews(runId) }
    val usage: Loader<RunUsage> = freshLoader { api.usage(runId) }

    private suspend fun loadedRun(): WorkflowRun = run.state.mapNotNull { it.valueOrNull }.first()

    fun refresh() {
        listOf(run, jobs, artifacts, annotations, pending, reviews).forEach { it.refresh() }
    }

    /** Looks for progress. Problems are not shown, because there will be a next time. */
    suspend fun poll(): Boolean {
        return try {
            val latest = api.run(runId, attempt).last().value
            val latestJobs = api.jobs(runId, attempt).last().value
            val before = run.state.value.valueOrNull
            // For some seconds after a run was started again GitHub still reports the attempt before.
            if (before != null && latest.runAttempt < before.runAttempt) return true
            run.update { latest }
            jobs.update { latestJobs }
            if (before?.state != latest.state) {
                artifacts.refresh()
                annotations.refresh()
                if (latest.state == RunState.Waiting) pending.refresh()
            }
            true
        } catch (_: GitHubException) {
            false
        }
    }

    /** [onDone] is called when the run is gone or has a new attempt, which means that this screen is about the past. */
    fun send(command: RunCommand, debug: Boolean, onDone: () -> Unit) {
        val before = run.state.value.valueOrNull ?: return
        run.update { it.after(command) }
        action(onError = { run.update { before } }) {
            api.send(command, runId, debug)
            showMessage(command.done)
            if (command == RunCommand.Delete || (command.isRerun && attempt != null)) onDone() else pollSoon()
        }
    }

    fun rerunJob(job: Job, debug: Boolean, onDone: () -> Unit) = action {
        api.rerunJob(job.id, debug)
        showMessage("Re-running ${job.name}")
        run.update { it.after(RunCommand.RerunFailed) }
        if (attempt != null) onDone() else pollSoon()
    }

    fun review(environments: List<Long>, approve: Boolean, comment: String, onDone: () -> Unit) {
        val before = pending.state.value.valueOrNull.orEmpty()
        pending.update { all -> all.filter { it.environment.id !in environments } }
        action("review", onError = { pending.update { before } }) {
            api.reviewDeployments(runId, environments, approve, comment)
            onDone()
            showMessage(if (approve) "Deployment approved" else "Deployment rejected")
            reviews.refresh()
            pollSoon()
        }
    }

    fun delete(artifact: Artifact) {
        val before = artifacts.state.value.valueOrNull.orEmpty()
        artifacts.update { it - artifact }
        action("artifact:${artifact.id}", onError = { artifacts.update { before } }) { api.deleteArtifact(artifact.id) }
    }

    fun download(artifact: Artifact) {
        files.download(artifact.archiveDownloadUrl, "${artifact.name}.zip")
        showMessage("Downloading ${artifact.name}.zip")
    }

    fun downloadLogs(run: WorkflowRun) {
        files.download(api.logsUrl(run.id, run.runAttempt), "logs_${run.id}.zip")
        showMessage("Downloading the logs of all jobs")
    }

    /** GitHub needs a moment until changes show up. */
    private suspend fun pollSoon() {
        delay(2.seconds)
        poll()
    }
}
