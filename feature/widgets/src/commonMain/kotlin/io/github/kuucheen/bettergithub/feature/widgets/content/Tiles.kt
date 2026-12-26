package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTile
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetWorkQuery

/** The most important ones come first, because small widgets only have room for four. */
internal suspend fun GitHubClient.work(): WidgetContent {
    val data = query(WidgetWorkQuery())
    fun tile(icon: WidgetIcon, tone: WidgetTone, title: String, path: String, count: Int) =
        WidgetTile(icon, tone, title, "${host.webUrl}/$path", formatCount(count))
    val login = data.viewer.login
    return WidgetContent(
        loadedAt = 0,
        tiles = listOf(
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues", "issues/assigned", data.issues.issueCount),
            tile(WidgetIcon.PullRequest, WidgetTone.Accent, "Pulls", "pulls", data.pulls.issueCount),
            tile(WidgetIcon.Eye, WidgetTone.Attention, "Reviews", "pulls/review-requested", data.reviewRequests.issueCount),
            tile(WidgetIcon.Discussion, WidgetTone.Done, "Discussions", "discussions", data.viewer.repositoryDiscussions.totalCount),
            tile(WidgetIcon.Repo, WidgetTone.Muted, "Repositories", "$login?tab=repositories", data.viewer.repositories.totalCount),
            tile(WidgetIcon.Star, WidgetTone.Attention, "Starred", "$login?tab=stars", data.viewer.starredRepositories.totalCount),
        ),
    )
}

internal fun GitHubClient.shortcuts(): WidgetContent {
    fun tile(icon: WidgetIcon, tone: WidgetTone, title: String, path: String) = WidgetTile(icon, tone, title, "${host.webUrl}/$path")
    return WidgetContent(
        loadedAt = 0,
        tiles = listOf(
            tile(WidgetIcon.Search, WidgetTone.Default, "Search", "search"),
            tile(WidgetIcon.Inbox, WidgetTone.Accent, "Inbox", "notifications"),
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues", "issues"),
            tile(WidgetIcon.PullRequest, WidgetTone.Success, "Pulls", "pulls"),
            tile(WidgetIcon.Flame, WidgetTone.Danger, "Trending", "trending"),
            tile(WidgetIcon.Plus, WidgetTone.Muted, "New repository", "new"),
        ),
    )
}
