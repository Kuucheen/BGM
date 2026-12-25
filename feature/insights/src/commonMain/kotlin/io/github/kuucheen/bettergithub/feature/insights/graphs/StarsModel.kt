package io.github.kuucheen.bettergithub.feature.insights.graphs

import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.daysOf
import io.github.kuucheen.bettergithub.feature.insights.charts.utcDate
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/** The stars given in one week that are still there. [days] begins with Sunday. */
@Serializable
internal data class StarWeek(val week: Long, val total: Long, val days: List<Long>)

@Serializable
private data class StarCount(val count: Long)

/** [weeks] begins with the oldest. [total] also contains the stars given before. */
internal data class StarHistory(val total: Long, val weeks: List<StarWeek>) {
    val before: Long get() = (total - weeks.sumOf { it.total }).coerceAtLeast(0)

    fun byWeek(): List<Interval> = weeks.map { Interval(utcDate(it.week), it.total) }

    /** The last [count] days, without those of the current week that haven't come yet. */
    fun lastDays(count: Int, today: Long): List<Interval> =
        weeks.takeLast(count / 7 + 2)
            .flatMap { daysOf(utcDate(it.week), it.days) }
            .filter { it.start.toEpochDays() <= today }
            .takeLast(count)
}

internal class StarsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val lastYear: Loader<StarHistory> = freshLoader { load { pages(1..PAGES_PER_YEAR).takeLast(WEEKS_PER_YEAR) } }

    /** The endpoint delivers 30 weeks at a time, so this takes a few dozen requests for the oldest repositories. */
    val allTime: Loader<StarHistory> = freshLoader {
        load {
            var weeks = emptyList<StarWeek>()
            var first = 1
            do {
                val batch = pages(first until first + PARALLEL)
                weeks = batch + weeks
                first += PARALLEL
            } while (batch.size == PARALLEL * WEEKS_PER_PAGE)
            weeks.dropWhile { it.total == 0L }
        }
    }

    private suspend fun load(weeks: suspend () -> List<StarWeek>): StarHistory = coroutineScope {
        val total = async { github.get<StarCount>("/repos/$repo/stargazers/count").count }
        StarHistory(weeks = weeks(), total = total.await())
    }

    /** The weeks on these [pages], oldest first. */
    private suspend fun pages(pages: IntRange): List<StarWeek> = coroutineScope {
        pages.map { page ->
            async { github.get<List<StarWeek>>("/repos/$repo/stargazers/history", "page" to page, "per_page" to WEEKS_PER_PAGE) }
        }.awaitAll().flatten().asReversed()
    }

    private companion object {
        const val WEEKS_PER_PAGE = 30
        const val WEEKS_PER_YEAR = 52
        const val PAGES_PER_YEAR = 2
        const val PARALLEL = 6
    }
}
