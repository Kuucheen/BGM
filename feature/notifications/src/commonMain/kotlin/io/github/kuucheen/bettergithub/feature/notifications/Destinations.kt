package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.graphql.FindDiscussionQuery
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** The screen this notification leads to, or null if GitHub has to be asked first, see [findRoute]. */
fun NotificationThread.route(): Route? {
    val number = number
    return when (type) {
        SubjectType.Issue -> number?.let { Route.Issue(repo, it, latestCommentId) } ?: Route.Issues(repo)
        SubjectType.PullRequest -> number?.let { Route.Pull(repo, it, commentId = latestCommentId) } ?: Route.Pulls(repo)
        SubjectType.Discussion -> number?.let { Route.Discussion(repo, it, latestCommentId) }
        SubjectType.Commit -> subject.url?.let { Route.Commit(repo, it.substringAfterLast('/')) } ?: Route.Commits(repo)
        SubjectType.Invitation -> Route.Invitations
        SubjectType.VulnerabilityAlert, SubjectType.DependabotAlerts -> Route.Security(repo)
        SubjectType.Advisory -> {
            val id = subject.url?.substringAfterLast('/')?.takeIf { it.startsWith("GHSA-") }
            if (id != null) Route.Advisory(repo, id) else Route.Security(repo)
        }
        SubjectType.Release, SubjectType.CheckSuite, SubjectType.WorkflowRun -> null
        SubjectType.Other -> Route.Repo(repo)
    }
}

/** The comment the notification is about. Review comments have numbers of their own that no link understands. */
private val NotificationThread.latestCommentId: Long?
    get() = subject.latestCommentUrl?.takeIf { "/comments/" in it && "/pulls/comments/" !in it }?.substringAfterLast('/')?.toLongOrNull()

/** Like [route], but looks up what the notification doesn't say, such as the workflow run behind a check suite. */
suspend fun GitHubClient.findRoute(thread: NotificationThread): Route = thread.route() ?: when (thread.type) {
    SubjectType.Discussion -> findDiscussion(thread) ?: Route.Discussions(thread.repo)
    SubjectType.Release -> findRelease(thread) ?: Route.Releases(thread.repo)
    else -> findWorkflowRun(thread) ?: Route.Actions(thread.repo)
}

private suspend fun GitHubClient.findDiscussion(thread: NotificationThread): Route? {
    val title = thread.subject.title
    val query = "repo:${thread.repo} in:title \"${title.replace("\"", " ")}\""
    val match = query(FindDiscussionQuery(query)).search.nodes.orEmpty().mapNotNull { it?.onDiscussion }
        .filter { it.title == title }.maxByOrNull { it.updatedAt }
    return match?.let { Route.Discussion(thread.repo, it.number) }
}

@Serializable
private data class ReleaseResponse(val tagName: String)

private suspend fun GitHubClient.findRelease(thread: NotificationThread): Route? {
    val url = thread.subject.url ?: return null
    return try {
        Route.Release(thread.repo, get<ReleaseResponse>(url).tagName)
    } catch (_: GitHubException.NotFound) {
        null
    }
}

@Serializable
private data class RunResponse(val id: Long, val name: String? = null, val updatedAt: Instant)

private suspend fun GitHubClient.findWorkflowRun(thread: NotificationThread): Route? {
    val title = WorkflowTitle.parse(thread.subject.title)
    val status = if (thread.type == SubjectType.WorkflowRun) "waiting" else title?.status
    val runs = getPage<RunResponse>("/repos/${thread.repo}/actions/runs", null, "branch" to title?.branch, "status" to status, itemsKey = "workflow_runs")
    val run = runs.items.filter { title == null || it.name == title.workflow }.minByOrNull { (it.updatedAt - thread.updatedAt).absoluteValue }
    return run?.let { Route.WorkflowRun(thread.repo, it.id) }
}

/** Notifications about workflows only name them in a sentence such as `CI workflow run failed for main branch`. */
internal data class WorkflowTitle(val workflow: String, val status: String?, val branch: String) {
    companion object {
        private val pattern = Regex("""^(.*) workflow run(?:, Attempt #\d+)? (\w+)(?: at startup)? for (.*) branch$""")

        fun parse(title: String): WorkflowTitle? {
            val (workflow, outcome, branch) = pattern.find(title)?.destructured ?: return null
            val status = when (outcome) {
                "failed" -> "failure"
                "succeeded" -> "success"
                "cancelled", "skipped" -> outcome
                else -> null
            }
            return WorkflowTitle(workflow, status, branch)
        }
    }
}
