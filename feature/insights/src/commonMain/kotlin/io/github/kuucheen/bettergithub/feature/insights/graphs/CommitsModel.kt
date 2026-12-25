package io.github.kuucheen.bettergithub.feature.insights.graphs

import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.utcDate
import io.github.kuucheen.bettergithub.feature.insights.shared.statistics
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.Serializable

/** The commits of one week. [days] begins with Sunday. */
@Serializable
internal data class CommitWeek(val week: Long, val total: Int, val days: List<Long>)

/** Commits by hour of the day, for the seven days of the week beginning with Sunday. */
internal typealias PunchCard = List<List<Long>>

/** The endpoint lists `[day, hour, commits]`. */
internal fun List<List<Long>>.toPunchCard(): PunchCard {
    val counts = List(7) { MutableList(24) { 0L } }
    forEach { (day, hour, commits) -> counts[day.toInt()][hour.toInt()] = commits }
    return counts
}

/** Lines added and deleted per week, as positive and negative numbers. */
internal fun List<List<Long>>.toCodeFrequency(): List<Interval> =
    map { (week, additions, deletions) -> Interval(utcDate(week), additions, deletions) }

internal class CommitsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val weeks: Loader<List<CommitWeek>> = freshLoader { github.statistics(repo, "commit_activity") }

    val punchCard: Loader<PunchCard> = freshLoader { github.statistics<List<List<Long>>>(repo, "punch_card").toPunchCard() }

    val codeFrequency: Loader<List<Interval>> = freshLoader {
        github.statistics<List<List<Long>>>(repo, "code_frequency").toCodeFrequency()
    }
}
