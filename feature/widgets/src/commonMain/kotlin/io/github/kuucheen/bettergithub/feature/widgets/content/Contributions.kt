package io.github.kuucheen.bettergithub.feature.widgets.content

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.ContributionLevel
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContributions
import io.github.kuucheen.bettergithub.feature.widgets.graphql.WidgetContributionsQuery

internal suspend fun GitHubClient.contributions(): WidgetContent {
    val calendar = query(WidgetContributionsQuery()).viewer.contributionsCollection.contributionCalendar
    val counts = calendar.weeks.flatMap { week -> week.contributionDays.map { it.contributionCount } }
    return WidgetContent(
        loadedAt = 0,
        contributions = WidgetContributions(
            total = calendar.totalContributions,
            today = counts.lastOrNull() ?: 0,
            streak = currentStreak(counts),
            longestStreak = longestStreak(counts),
            weeks = calendar.weeks.map { week ->
                weekText(week.contributionDays.associate { it.weekday to it.contributionLevel.toLevel() })
            },
        ),
    )
}

/** The levels by weekday, where 0 is Sunday. */
internal fun weekText(levels: Map<Int, Int>): String = (0..6).joinToString("") { levels[it]?.toString() ?: "-" }

/** Days in a row up to today. As long as today isn't over, a day without contributions doesn't end it. */
internal fun currentStreak(counts: List<Int>): Int =
    (if (counts.lastOrNull() == 0) counts.dropLast(1) else counts).takeLastWhile { it > 0 }.size

internal fun longestStreak(counts: List<Int>): Int = counts.runningFold(0) { days, count -> if (count > 0) days + 1 else 0 }.max()

private fun ContributionLevel.toLevel(): Int = when (this) {
    ContributionLevel.FIRST_QUARTILE -> 1
    ContributionLevel.SECOND_QUARTILE -> 2
    ContributionLevel.THIRD_QUARTILE -> 3
    ContributionLevel.FOURTH_QUARTILE -> 4
    else -> 0
}
