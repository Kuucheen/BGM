package io.github.kuucheen.bettergithub.feature.insights.graphs

import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.utcDate
import kotlinx.serialization.Serializable

/** What one person did in every week since the repository was created. */
@Serializable
internal data class ContributorStats(val author: Author? = null, val weeks: List<Week> = emptyList()) {
    @Serializable
    data class Author(val login: String, val avatarUrl: String)

    /** [w] is the start of the week, followed by the lines added and deleted and the commits. */
    @Serializable
    data class Week(val w: Long, val a: Long = 0, val d: Long = 0, val c: Long = 0)
}

internal enum class Metric(val title: String, val unit: String) {
    Commits("Commits", "commits"),
    Additions("Additions", "additions"),
    Deletions("Deletions", "deletions");

    fun of(week: ContributorStats.Week): Long = when (this) {
        Commits -> week.c
        Additions -> week.a
        Deletions -> week.d
    }
}

internal enum class Period(val title: String, val caption: String, val weeks: Int) {
    All("All time", "since the first commit", Int.MAX_VALUE),
    TwoYears("Last 24 months", "in the last 24 months", 104),
    Year("Last 12 months", "in the last 12 months", 52),
    HalfYear("Last 6 months", "in the last 6 months", 26),
    Quarter("Last 3 months", "in the last 3 months", 13),
    Month("Last month", "in the last month", 5),
}

/** Somebody's work within the chosen period. [values] has one number per week. */
internal data class Contributor(
    val author: ContributorStats.Author,
    val commits: Long,
    val additions: Long,
    val deletions: Long,
    val values: List<Long>,
)

/** The contributors in one [Period], those who did most first, and what all of them did together. */
internal data class Contributions(val weeks: List<Interval>, val contributors: List<Contributor>, val max: Long)

internal fun List<ContributorStats>.contributions(period: Period, metric: Metric): Contributions {
    val recent = map { it.author to it.weeks.takeLast(period.weeks) }
    val weeks = recent.maxByOrNull { (_, weeks) -> weeks.size }?.second.orEmpty()
    // People without an account count for the total, but there is nobody to show.
    val totals = weeks.indices.map { index -> recent.sumOf { (_, weeks) -> weeks.getOrNull(index)?.let(metric::of) ?: 0 } }
    val contributors = recent.mapNotNull { (author, weeks) ->
        author?.let {
            Contributor(it, weeks.sumOf { w -> w.c }, weeks.sumOf { w -> w.a }, weeks.sumOf { w -> w.d }, weeks.map(metric::of).condensed())
        }
    }.filter { it.values.sum() > 0 }.sortedByDescending { it.values.sum() }
    return Contributions(
        weeks = weeks.mapIndexed { index, week -> Interval(utcDate(week.w), totals[index]) },
        contributors = contributors,
        max = contributors.maxOfOrNull { it.values.max() } ?: 0,
    )
}

/** A small chart can't show hundreds of weeks, so that neighbors are added up until about a hundred numbers remain. */
internal fun List<Long>.condensed(limit: Int = 100): List<Long> =
    chunked(((size + limit - 1) / limit).coerceAtLeast(1)) { it.sum() }

/** GitHub doesn't count lines in repositories with 10,000 commits or more, and reports none at all. */
internal val List<ContributorStats>.countsLines: Boolean get() = any { person -> person.weeks.any { it.a > 0 || it.d > 0 } }
