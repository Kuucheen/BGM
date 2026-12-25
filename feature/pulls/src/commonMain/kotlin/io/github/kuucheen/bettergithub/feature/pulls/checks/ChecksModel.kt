package io.github.kuucheen.bettergithub.feature.pulls.checks

import io.github.kuucheen.bettergithub.core.conversation.toCheckState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckConclusionState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullChecksQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.WorkflowsAwaitingApprovalQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.fragment.CheckRunItem
import io.github.kuucheen.bettergithub.feature.pulls.graphql.fragment.StatusItem

/** The checks of a pull request, for the merge box and the "Checks" tab. */
class ChecksModel(private val repo: RepoId, private val number: Int, private val github: GitHubClient) : ScreenModel() {

    val checks: Loader<List<Check>> = freshLoader { loadAll() }

    /** Runs of workflows that a maintainer has to approve because the author is new here. */
    val awaitingApproval: Loader<List<Long>> = freshLoader {
        val pull = github.query(WorkflowsAwaitingApprovalQuery(repo.owner, repo.name, number)).repository?.pullRequest
        pull?.headRef?.target?.onCommit?.checkSuites?.nodes.orEmpty()
            .filter { it?.conclusion == CheckConclusionState.ACTION_REQUIRED }
            .mapNotNull { it?.workflowRun?.url?.trailingId() }
    }

    private suspend fun loadAll(): List<Check> {
        val checks = mutableListOf<Check>()
        var cursor: String? = null
        do {
            val pull = github.query(PullChecksQuery(repo.owner, repo.name, number, cursor)).repository?.pullRequest
                ?: throw GitHubException.NotFound()
            val page = pull.statusCheckRollup?.contexts ?: break
            page.nodes.orEmpty().mapNotNullTo(checks) { it?.checkRunItem?.toCheck() ?: it?.statusItem?.toCheck() }
            cursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }
        } while (cursor != null)
        return checks
    }

    fun rerunFailed(group: CheckGroup) = rerun(group) { runId -> github.post<Unit>("/repos/$repo/actions/runs/$runId/rerun-failed-jobs") }

    fun rerunAll(group: CheckGroup) = rerun(group) { runId -> github.post<Unit>("/repos/$repo/actions/runs/$runId/rerun") }

    /** Starts all checks of [group] again. GitHub Actions can do that for [workflow] runs, other apps only for their whole suite. */
    private fun rerun(group: CheckGroup, workflow: suspend (runId: Long) -> Unit) = action("rerun:${group.key.suiteId}") {
        val runId = group.key.workflowRunId
        if (runId != null) {
            workflow(runId)
        } else {
            group.checks.filter { it.checkRunId != null && it.state in RERUNNABLE }.forEach { rerequest(it.checkRunId!!) }
        }
        showQueued { it.group == group.key }
    }

    fun rerun(check: Check) = action("rerun:${check.id}") {
        val id = check.checkRunId ?: return@action
        if (check.group.workflowRunId != null) github.post<Unit>("/repos/$repo/actions/jobs/$id/rerun") else rerequest(id)
        showQueued { it.id == check.id }
    }

    private suspend fun rerequest(checkRunId: Long) = github.post<Unit>("/repos/$repo/check-runs/$checkRunId/rerequest")

    /** GitHub needs a few seconds until it reports the new attempt. */
    private fun showQueued(affected: (Check) -> Boolean) {
        val queued = { check: Check -> check.copy(state = CheckState.Queued, startedAt = null, completedAt = null) }
        checks.update { all -> all.map { if (affected(it) && it.state in RERUNNABLE) queued(it) else it } }
        showMessage("Checks were started again")
    }

    fun approveWorkflows(runIds: List<Long>) = action("approve") {
        runIds.forEach { github.post<Unit>("/repos/$repo/actions/runs/$it/approve") }
        awaitingApproval.update { emptyList() }
        checks.refresh()
    }

    private companion object {
        val RERUNNABLE = setOf(CheckState.Failure, CheckState.Cancelled, CheckState.ActionRequired)
    }
}

private fun CheckRunItem.toCheck() = Check(
    id = id,
    name = name,
    state = checkState(status, conclusion),
    description = title,
    isRequired = isRequired,
    group = CheckGroupKey(
        title = checkSuite.workflowRun?.workflow?.name ?: checkSuite.app?.name ?: "Checks",
        event = checkSuite.workflowRun?.event,
        logoUrl = checkSuite.app?.logoUrl,
        suiteId = checkSuite.id,
        workflowRunId = checkSuite.workflowRun?.url?.trailingId(),
    ),
    startedAt = startedAt,
    completedAt = completedAt,
    detailsUrl = detailsUrl,
    annotations = annotations?.totalCount ?: 0,
    checkRunId = url.trailingId(),
)

private fun StatusItem.toCheck() = Check(
    id = id,
    name = context,
    state = statusState.toCheckState() ?: CheckState.Pending,
    description = description,
    isRequired = isRequired,
    group = CheckGroupKey("Commit statuses"),
    detailsUrl = targetUrl,
)

/** The number at the end of addresses such as `https://github.com/cli/cli/actions/runs/51646034844`. */
private fun String.trailingId(): Long? = substringBefore('?').substringAfterLast('/').toLongOrNull()
