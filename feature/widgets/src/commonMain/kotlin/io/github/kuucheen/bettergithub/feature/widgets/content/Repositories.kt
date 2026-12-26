package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTile
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetReleasesQuery
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetRepositoryQuery
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** Everything about one repository at a glance: numbers as tiles, the latest commit and release as rows. */
internal suspend fun GitHubClient.repository(name: String): WidgetContent {
    val repository = query(WidgetRepositoryQuery(name.substringBefore('/'), name.substringAfter('/'))).repository
        ?: throw GitHubException.NotFound()
    val url = repository.url
    fun tile(icon: WidgetIcon, tone: WidgetTone, title: String, path: String, count: Int) =
        WidgetTile(icon, tone, title, "$url/$path", formatCount(count))
    return WidgetContent(
        loadedAt = 0,
        description = repository.description?.ifBlank { null },
        tiles = listOf(
            tile(WidgetIcon.Star, WidgetTone.Attention, "Stars", "stargazers", repository.stargazerCount),
            tile(WidgetIcon.Fork, WidgetTone.Muted, "Forks", "forks", repository.forkCount),
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues", "issues", repository.issues.totalCount),
            tile(WidgetIcon.PullRequest, WidgetTone.Success, "Pulls", "pulls", repository.pullRequests.totalCount),
        ),
        rows = listOfNotNull(repository.defaultBranchRef?.target?.onCommit?.toRow(), repository.latestRelease?.toRow()),
    )
}

private fun WidgetRepositoryQuery.OnCommit.toRow(): WidgetRow {
    val status = statusCheckRollup?.state.toStatus()
    return WidgetRow(
        WidgetIcon.Commit, WidgetTone.Muted, messageHeadline, "Latest commit", url, committedDate.epochSeconds, status?.text,
        status?.tone ?: WidgetTone.Muted,
    )
}

private fun WidgetRepositoryQuery.LatestRelease.toRow() =
    WidgetRow(WidgetIcon.Tag, WidgetTone.Muted, releaseTitle(name, tagName), "Latest release", url, publishedAt?.epochSeconds)

private fun StatusState?.toStatus(): RowStatus? = when (this) {
    StatusState.SUCCESS -> RowStatus("Checks passed", WidgetTone.Success)
    StatusState.FAILURE, StatusState.ERROR -> RowStatus("Checks failing", WidgetTone.Danger)
    StatusState.PENDING, StatusState.EXPECTED -> RowStatus("Checks running", WidgetTone.Attention)
    else -> null
}

/** The latest releases of the repositories the user starred last. */
internal suspend fun GitHubClient.releases(): WidgetContent {
    val rows = query(WidgetReleasesQuery()).viewer.starredRepositories.nodes.orEmpty().filterNotNull().mapNotNull { repository ->
        val release = repository.latestRelease ?: return@mapNotNull null
        val title = "${repository.nameWithOwner.substringAfter('/')} ${release.tagName}"
        WidgetRow(WidgetIcon.Tag, WidgetTone.Success, title, repository.nameWithOwner, release.url, release.publishedAt?.epochSeconds)
    }
    return WidgetContent(0, rows = rows.sortedByDescending { it.time }.take(MAX_ROWS))
}

/** In the order the user gave them. */
internal suspend fun GitHubClient.favorites(names: List<String>): WidgetContent {
    if (names.isEmpty()) return WidgetContent(0)
    val shown = names.take(MAX_ROWS)
    val found = repositories(shown.joinToString(" ") { "repo:$it" } + " fork:true") { it.pushedAt }.associateBy { it.title.lowercase() }
    // The search doesn't find repositories that were renamed. Their old address still works.
    val rows = shown.map { found[it.lowercase()] ?: WidgetRow(WidgetIcon.Repo, WidgetTone.Muted, it, "", "${host.webUrl}/$it") }
    return WidgetContent(0, rows = rows)
}

/** The new repositories with the most stars. GitHub has no API for its own list of trending ones. */
internal suspend fun GitHubClient.trending(now: Instant): WidgetContent {
    val weekAgo = now.toLocalDateTime(TimeZone.UTC).date.minus(DatePeriod(days = 7))
    return WidgetContent(0, rows = repositories("created:>=$weekAgo sort:stars-desc") { null })
}

private suspend fun GitHubClient.repositories(search: String, time: (WidgetRepositoriesQuery.OnRepository) -> Instant?): List<WidgetRow> =
    query(WidgetRepositoriesQuery(search)).search.nodes.orEmpty().mapNotNull { it?.onRepository }.map {
        WidgetRow(
            icon = WidgetIcon.Repo,
            tone = WidgetTone.Muted,
            title = it.nameWithOwner,
            detail = it.description.orEmpty(),
            url = it.url,
            time = time(it)?.epochSeconds,
            status = formatCount(it.stargazerCount) + if (it.stargazerCount == 1) " star" else " stars",
            statusTone = WidgetTone.Attention,
        )
    }

/** Many releases are only named after their tag, or not at all. */
private fun releaseTitle(name: String?, tag: String) = name?.ifBlank { null } ?: tag
