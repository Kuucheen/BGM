package io.github.kuucheen.bettergithub.feature.insights.project

import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

@Serializable
internal data class TrafficDay(val timestamp: Instant, val count: Long, val uniques: Long)

/** [uniques] is less than the sum of the days, because people who come back count once. */
@Serializable
internal data class Views(val count: Long, val uniques: Long, val views: List<TrafficDay> = emptyList())

@Serializable
internal data class Clones(val count: Long, val uniques: Long, val clones: List<TrafficDay> = emptyList())

@Serializable
internal data class Referrer(val referrer: String, val count: Long, val uniques: Long)

@Serializable
internal data class PopularPath(val path: String, val title: String, val count: Long, val uniques: Long)

internal class TrafficChart(val count: Long, val uniques: Long, val days: List<Interval>)

internal class Traffic(val views: TrafficChart, val clones: TrafficChart, val referrers: List<Referrer>, val paths: List<PopularPath>)

private const val DAYS = 14

/** GitHub leaves out days without visitors. */
internal fun List<TrafficDay>.fillDays(today: LocalDate): List<Interval> {
    val byDate = associateBy { it.timestamp.toLocalDateTime(TimeZone.UTC).date }
    val start = today.minus(DatePeriod(days = DAYS - 1))
    return List(DAYS) { index ->
        val date = start.plus(DatePeriod(days = index))
        Interval(date, byDate[date]?.count ?: 0, byDate[date]?.uniques ?: 0)
    }
}

/** Visitors of the last two weeks. Only people who may push to the repository can see them. */
internal class TrafficModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val traffic: Loader<Traffic> = freshLoader {
        coroutineScope {
            val today = Clock.System.todayIn(TimeZone.UTC)
            val views = async { github.get<Views>("/repos/$repo/traffic/views") }
            val clones = async { github.get<Clones>("/repos/$repo/traffic/clones") }
            val referrers = async { github.get<List<Referrer>>("/repos/$repo/traffic/popular/referrers") }
            val paths = async { github.get<List<PopularPath>>("/repos/$repo/traffic/popular/paths") }
            Traffic(
                views.await().let { TrafficChart(it.count, it.uniques, it.views.fillDays(today)) },
                clones.await().let { TrafficChart(it.count, it.uniques, it.clones.fillDays(today)) },
                referrers.await(),
                paths.await(),
            )
        }
    }
}
