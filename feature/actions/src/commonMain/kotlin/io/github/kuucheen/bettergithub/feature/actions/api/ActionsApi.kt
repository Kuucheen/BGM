package io.github.kuucheen.bettergithub.feature.actions.api

import androidx.compose.foundation.lazy.items
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckRunType
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.actions.graphql.RunAnnotationsQuery
import io.github.kuucheen.bettergithub.feature.actions.workflow.WorkflowFile
import io.github.kuucheen.bettergithub.feature.actions.workflow.parseWorkflowFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** What the list of runs is narrowed down to. The values are those of GitHub's API. */
data class RunFilter(
    val workflowId: Long? = null,
    val event: String? = null,
    val status: String? = null,
    val branch: String? = null,
    val actor: String? = null,
) {
    /** Choosing a workflow doesn't count: it is a place to be, not something to reset. */
    val isActive: Boolean get() = event != null || status != null || branch != null || actor != null
}

enum class CacheOrder(val title: String, val sort: String, val direction: String) {
    RecentlyUsed("Recently used", "last_accessed_at", "desc"),
    LeastRecentlyUsed("Least recently used", "last_accessed_at", "asc"),
    Newest("Newest", "created_at", "desc"),
    Oldest("Oldest", "created_at", "asc"),
    Largest("Largest size", "size_in_bytes", "desc"),
    Smallest("Smallest size", "size_in_bytes", "asc"),
}

/** The part of GitHub's REST API that is about the Actions of [repo]. */
class ActionsApi(private val github: GitHubClient, private val repo: RepoId) {
    private val root = "/repos/${repo.owner}/${repo.name}"
    private val actions = "$root/actions"

    // region Workflows

    fun workflows(): Flow<Cached<List<Workflow>>> =
        github.cachedGet<WorkflowPage>("$actions/workflows", "per_page" to PAGE_SIZE)
            .completed({ it.workflows }, { it.id }, { it.totalCount }) { page ->
                github.get<WorkflowPage>("$actions/workflows", "per_page" to PAGE_SIZE, "page" to page)
            }

    suspend fun workflowFile(path: String, ref: String?): WorkflowFile =
        github.getText("$root/contents/${path.encodePath()}", "ref" to ref).let { withContext(Dispatchers.Default) { parseWorkflowFile(it) } }

    suspend fun setWorkflowEnabled(id: Long, enabled: Boolean) =
        github.put<Unit>("$actions/workflows/$id/${if (enabled) "enable" else "disable"}")

    /** Starts a workflow and returns the ID of the run, unless the server is too old to tell. */
    suspend fun dispatch(workflowId: Long, ref: String, inputs: Map<String, String>): Long? {
        val body = jsonBody("ref" to ref, "inputs" to inputs, "return_run_details" to true)
        return try {
            github.post<DispatchedRun>("$actions/workflows/$workflowId/dispatches", body).workflowRunId
        } catch (_: GitHubException.Unexpected) {
            // Older GitHub Enterprise Servers start the run too, but answer with nothing.
            null
        }
    }

    suspend fun environments(): List<String> =
        github.get<Environments>("$root/environments", "per_page" to PAGE_SIZE).environments.map { it.name }

    /** Only administrators may ask whether Actions is turned on. */
    suspend fun isEnabled(): Boolean = github.get<ActionsPermissions>("$actions/permissions").enabled

    // endregion

    // region Runs

    suspend fun runs(filter: RunFilter, cursor: String?): Page<WorkflowRun> = github.getPage(
        if (filter.workflowId == null) "$actions/runs" else "$actions/workflows/${filter.workflowId}/runs",
        cursor,
        "event" to filter.event,
        "status" to filter.status,
        "branch" to filter.branch,
        "actor" to filter.actor,
        itemsKey = "workflow_runs",
    )

    fun run(id: Long, attempt: Int?): Flow<Cached<WorkflowRun>> = github.cachedGet("$actions/runs/$id${attemptPath(attempt)}")

    /** The number of the attempt that starting a run again leads to. */
    suspend fun nextAttempt(runId: Long): Int = run(runId, attempt = null).last().value.runAttempt + 1

    fun jobs(runId: Long, attempt: Int?): Flow<Cached<List<Job>>> {
        val path = "$actions/runs/$runId${attemptPath(attempt)}/jobs"
        return github.cachedGet<JobPage>(path, "per_page" to PAGE_SIZE).completed({ it.jobs }, { it.id }, { it.totalCount }) { page ->
            github.get<JobPage>(path, "per_page" to PAGE_SIZE, "page" to page)
        }
    }

    fun artifacts(runId: Long): Flow<Cached<List<Artifact>>> =
        github.cachedGet<ArtifactPage>("$actions/runs/$runId/artifacts", "per_page" to PAGE_SIZE)
            .completed({ it.artifacts }, { it.id }, { it.totalCount }) { page ->
                github.get<ArtifactPage>("$actions/runs/$runId/artifacts", "per_page" to PAGE_SIZE, "page" to page)
            }

    suspend fun deleteArtifact(id: Long) = github.delete("$actions/artifacts/$id")

    suspend fun annotations(suiteId: String, attempt: Int?): List<Annotation> {
        val type = if (attempt == null) CheckRunType.LATEST else CheckRunType.ALL
        val annotations = mutableListOf<Annotation>()
        var cursor: String? = null
        repeat(MAX_ANNOTATION_PAGES) {
            val page = github.query(RunAnnotationsQuery(suiteId, type, cursor)).node?.onCheckSuite?.checkRuns ?: return annotations
            page.nodes.orEmpty().filterNotNull().forEach { annotations += it.toAnnotations() }
            if (!page.pageInfo.hasNextPage) return annotations
            cursor = page.pageInfo.endCursor
        }
        return annotations
    }

    suspend fun usage(runId: Long): RunUsage = github.get("$actions/runs/$runId/timing")

    suspend fun send(command: RunCommand, runId: Long, debug: Boolean = false) {
        val run = "$actions/runs/$runId"
        val rerun = if (debug) jsonBody("enable_debug_logging" to true) else null
        when (command) {
            RunCommand.Approve -> github.post<Unit>("$run/approve")
            RunCommand.RerunAll -> github.post<Unit>("$run/rerun", rerun)
            RunCommand.RerunFailed -> github.post<Unit>("$run/rerun-failed-jobs", rerun)
            RunCommand.Cancel -> github.post<Unit>("$run/cancel")
            RunCommand.ForceCancel -> github.post<Unit>("$run/force-cancel")
            RunCommand.DeleteLogs -> github.delete("$run/logs")
            RunCommand.Delete -> github.delete(run)
        }
    }

    fun logsUrl(runId: Long, attempt: Int): String = "${github.host.apiUrl}$actions/runs/$runId/attempts/$attempt/logs"

    // endregion

    // region Deployments

    suspend fun pendingDeployments(runId: Long): List<PendingDeployment> = github.get("$actions/runs/$runId/pending_deployments")

    suspend fun deploymentReviews(runId: Long): List<DeploymentReview> = github.get("$actions/runs/$runId/approvals")

    suspend fun reviewDeployments(runId: Long, environments: List<Long>, approve: Boolean, comment: String) {
        val state = if (approve) "approved" else "rejected"
        github.post<Unit>(
            "$actions/runs/$runId/pending_deployments",
            jsonBody("environment_ids" to environments, "state" to state, "comment" to comment),
        )
    }

    // endregion

    // region Jobs

    fun job(id: Long): Flow<Cached<Job>> = github.cachedGet("$actions/jobs/$id")

    suspend fun rerunJob(id: Long, debug: Boolean) =
        github.post<Unit>("$actions/jobs/$id/rerun", if (debug) jsonBody("enable_debug_logging" to true) else null)

    suspend fun jobLog(id: Long): ByteArray = github.getBytes("$actions/jobs/$id/logs")

    /** Unlike [jobLog] this works while the job is still running, for steps that are done. */
    suspend fun stepLog(jobId: Long, step: Int): ByteArray = github.getBytes("$actions/jobs/$jobId/steps/$step/logs")

    // endregion

    // region Caches and runners

    suspend fun caches(order: CacheOrder, key: String?, branch: String?, cursor: String?): Page<Cache> = github.getPage(
        "$actions/caches", cursor,
        "sort" to order.sort,
        "direction" to order.direction,
        "key" to key,
        "ref" to branch?.let { "refs/heads/$it" },
        itemsKey = "actions_caches",
    )

    suspend fun cacheUsage(): CacheUsage = github.get("$actions/cache/usage")

    suspend fun cacheLimit(): CacheLimit = github.get("$actions/cache/storage-limit")

    suspend fun deleteCache(id: Long) = github.delete("$actions/caches/$id")

    suspend fun runners(cursor: String?): Page<Runner> = github.getPage("$actions/runners", cursor, itemsKey = "runners")

    suspend fun runnerGroups(): List<RunnerGroup> = github.getPage<RunnerGroup>(
        "/orgs/${repo.owner}/actions/runner-groups",
        null,
        "visible_to_repository" to repo.name,
        itemsKey = "runner_groups",
        perPage = PAGE_SIZE,
    ).items

    suspend fun removeRunner(id: Long) = github.delete("$actions/runners/$id")

    // endregion

    private fun attemptPath(attempt: Int?) = if (attempt == null) "" else "/attempts/$attempt"

    /** Adds the entries of all further pages. Entries can move to the next page in between, so [id] sorts out doubles. A stored first page is shown as it is until the current one arrives. */
    private fun <P, T> Flow<Cached<P>>.completed(
        items: (P) -> List<T>,
        id: (T) -> Long,
        total: (P) -> Int,
        load: suspend (page: Int) -> P,
    ): Flow<Cached<List<T>>> =
        map { cached ->
            val all = items(cached.value).toMutableList()
            var page = 2
            while (cached.isFresh && all.size < total(cached.value) && page <= MAX_PAGES) {
                val more = items(load(page++))
                if (more.isEmpty()) break
                all += more
            }
            Cached(all.distinctBy(id), cached.isFresh)
        }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 10
        const val MAX_ANNOTATION_PAGES = 5
    }
}
