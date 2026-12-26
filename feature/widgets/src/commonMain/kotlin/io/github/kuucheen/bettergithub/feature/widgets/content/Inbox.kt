package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
internal data class InboxThread(val reason: String, val updatedAt: Instant, val subject: Subject, val repository: Repository) {
    @Serializable
    data class Subject(val title: String, val type: String, val url: String? = null)

    @Serializable
    data class Repository(val fullName: String)
}

/** The unread notifications. GitHub doesn't tell how many there are, only whether there are more than on this page. */
internal suspend fun GitHubClient.inbox(): WidgetContent {
    val page = getPage<InboxThread>("/notifications", null, "all" to false, perPage = 50)
    val count = "${page.items.size}" + if (page.nextCursor != null) "+" else ""
    return WidgetContent(0, count = count, rows = page.items.take(MAX_ROWS).map { it.toRow(host.webUrl) })
}

internal fun InboxThread.toRow(webUrl: String): WidgetRow {
    val repo = repository.fullName
    val number = subject.url?.substringAfterLast('/')?.toIntOrNull()
    fun row(icon: WidgetIcon, tone: WidgetTone, page: String, detail: String = repo) =
        WidgetRow(icon, tone, subject.title, detail, "$webUrl/$repo$page", updatedAt.epochSeconds, reason.toStatus())

    fun numbered(icon: WidgetIcon, tone: WidgetTone, one: String, all: String) =
        if (number == null) row(icon, tone, "/$all") else row(icon, tone, "/$one/$number", "$repo #$number")
    return when (subject.type) {
        "Issue" -> numbered(WidgetIcon.IssueOpened, WidgetTone.Success, "issues", "issues")
        "PullRequest" -> numbered(WidgetIcon.PullRequest, WidgetTone.Success, "pull", "pulls")
        "Discussion" -> numbered(WidgetIcon.Discussion, WidgetTone.Muted, "discussions", "discussions")
        "Release" -> row(WidgetIcon.Tag, WidgetTone.Muted, "/releases")
        "CheckSuite", "WorkflowRun" -> row(WidgetIcon.Play, WidgetTone.Muted, "/actions")
        "Commit" -> row(WidgetIcon.Commit, WidgetTone.Muted, subject.url?.let { "/commit/${it.substringAfterLast('/')}" } ?: "/commits")
        "RepositoryInvitation" -> row(WidgetIcon.Mail, WidgetTone.Accent, "").copy(url = "$webUrl/notifications")
        "RepositoryVulnerabilityAlert", "RepositoryDependabotAlertsThread", "RepositoryAdvisory" ->
            row(WidgetIcon.Shield, WidgetTone.Danger, "/security")
        else -> row(WidgetIcon.Repo, WidgetTone.Muted, "")
    }
}

/** What the inbox of the app calls these reasons. */
private fun String.toStatus(): String = when (this) {
    "mention" -> "Mentioned"
    "team_mention" -> "Team mentioned"
    "assign" -> "Assigned"
    "comment" -> "Commented"
    "manual" -> "Subscribed manually"
    "ci_activity" -> "CI activity"
    "subscribed" -> "Watching"
    else -> replace('_', ' ').replaceFirstChar(Char::uppercase)
}
