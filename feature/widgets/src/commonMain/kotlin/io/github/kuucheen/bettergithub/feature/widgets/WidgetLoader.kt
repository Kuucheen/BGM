package io.github.kuucheen.bettergithub.feature.widgets

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.widgets.content.contributions
import io.github.kuucheen.bettergithub.feature.widgets.content.favorites
import io.github.kuucheen.bettergithub.feature.widgets.content.inbox
import io.github.kuucheen.bettergithub.feature.widgets.content.issues
import io.github.kuucheen.bettergithub.feature.widgets.content.pulls
import io.github.kuucheen.bettergithub.feature.widgets.content.releases
import io.github.kuucheen.bettergithub.feature.widgets.content.repository
import io.github.kuucheen.bettergithub.feature.widgets.content.shortcuts
import io.github.kuucheen.bettergithub.feature.widgets.content.trending
import io.github.kuucheen.bettergithub.feature.widgets.content.work
import io.github.kuucheen.bettergithub.feature.widgets.content.workflowRuns
import kotlin.time.Clock

/** Asks GitHub for the content of widgets. [favorites] are the repositories the user chose in the app, as `owner/name`. */
internal class WidgetLoader(
    private val github: GitHubClient,
    private val favorites: List<String>,
    private val clock: Clock = Clock.System,
) {
    suspend fun load(key: WidgetKey): WidgetContent {
        val now = clock.now()
        val repository = key.repository.orEmpty()
        val content = when (key.kind) {
            WidgetKind.Inbox -> github.inbox()
            WidgetKind.Pulls -> github.pulls("is:open is:pr author:@me archived:false sort:updated-desc", showState = true)
            WidgetKind.Reviews -> github.pulls("is:open is:pr review-requested:@me archived:false sort:updated-desc")
            WidgetKind.Issues -> github.issues("is:open is:issue assignee:@me archived:false sort:updated-desc")
            WidgetKind.Work -> github.work()
            WidgetKind.Contributions, WidgetKind.Streak -> github.contributions()
            WidgetKind.Favorites -> github.favorites(favorites)
            WidgetKind.Releases -> github.releases()
            WidgetKind.Trending -> github.trending(now)
            WidgetKind.Shortcuts -> github.shortcuts()
            WidgetKind.Repository -> github.repository(repository)
            WidgetKind.Runs -> github.workflowRuns(repository)
            WidgetKind.OpenIssues -> github.issues("repo:$repository is:open is:issue sort:updated-desc", showRepository = false)
            WidgetKind.OpenPulls ->
                github.pulls("repo:$repository is:open is:pr sort:updated-desc", showState = true, showRepository = false)
        }
        // Titles can contain code, which widgets have no other font for.
        return content.copy(loadedAt = now.epochSeconds, rows = content.rows.map { it.copy(title = it.title.replace("`", "")) })
    }
}
