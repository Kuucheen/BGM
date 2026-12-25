package io.github.kuucheen.bettergithub.feature.search.explore

import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** The periods of github.com/trending. [webName] is what they are called in its address. */
enum class TrendingPeriod(val title: String, val webName: String, val length: DatePeriod) {
    Day("Today", "daily", DatePeriod(days = 1)),
    Week("This week", "weekly", DatePeriod(days = 7)),
    Month("This month", "monthly", DatePeriod(months = 1)),
}

/**
 * Finds the new repositories with the most stars. GitHub's API doesn't tell how many stars a repository gained in a
 * period, which github.com/trending is based on, except when all of them are from that period.
 */
fun trendingSearch(period: TrendingPeriod, filters: SearchQuery, today: LocalDate): String =
    "$filters created:>=${today.minus(period.length)} sort:stars-desc".trim()

/** The page on github.com with the real trending repositories, below [trendingUrl]. */
fun trendingPage(trendingUrl: String, period: TrendingPeriod, language: String?): String {
    val path = language?.let { "/${it.lowercase().replace(' ', '-').encodeSegment()}" }.orEmpty()
    return "$trendingUrl$path?since=${period.webName}"
}
