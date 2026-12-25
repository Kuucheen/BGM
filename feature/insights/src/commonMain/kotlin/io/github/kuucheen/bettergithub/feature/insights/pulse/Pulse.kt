package io.github.kuucheen.bettergithub.feature.insights.pulse

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal enum class PulsePeriod(val title: String, val length: Duration) {
    Day("24 hours", 1.days),
    ThreeDays("3 days", 3.days),
    Week("1 week", 7.days),
    Month("1 month", 30.days);

    /** Rounded to hours, so that opening the page again within the hour shows the stored result. */
    fun start(now: Instant = Clock.System.now()): Instant =
        Instant.fromEpochSeconds((now - length).epochSeconds / 1.hours.inWholeSeconds * 1.hours.inWholeSeconds)
}

/** The searches behind the lists of the page. They also open the complete lists. */
internal class PulseSearches(since: Instant) {
    val mergedPulls = "is:pr is:merged merged:>=$since"
    val openedPulls = "is:pr is:open created:>=$since"
    val closedIssues = "is:issue is:closed closed:>=$since"
    val openedIssues = "is:issue is:open created:>=$since"

    /** Still open, older than the period, and talked about during it. */
    val unresolved = "is:open created:<$since updated:>=$since sort:updated-desc"
}

internal fun String.within(repo: RepoId): String = "repo:$repo $this"

/** Up to ten entries of a list with [count] entries. */
internal data class PulseSection(val count: Int, val entries: List<PulseEntry>)

internal data class PulseEntry(
    val number: Int, val isPull: Boolean, val title: String, val state: SubjectState, val author: String?, val time: Instant,
)

internal data class PulseRelease(
    val name: String, val tag: String, val isPrerelease: Boolean, val author: String?, val publishedAt: Instant,
)

internal data class Pulse(
    val mergedPulls: PulseSection,
    val openedPulls: PulseSection,
    val closedIssues: PulseSection,
    val openedIssues: PulseSection,
    val unresolved: PulseSection,
    val releases: List<PulseRelease>,
) {
    val activePulls get() = mergedPulls.count + openedPulls.count
    val activeIssues get() = closedIssues.count + openedIssues.count
    val isQuiet get() = activePulls + activeIssues + unresolved.count + releases.size == 0
}

internal class PulseCommit(
    val login: String?, val name: String?, val avatarUrl: String?, val additions: Int, val deletions: Int, val isMerge: Boolean,
)

internal data class Committer(val name: String, val login: String?, val avatarUrl: String?, val commits: Int)

/** What was pushed to [branch], without merges. */
internal data class PulseCommits(
    val branch: String,
    val commits: Int,
    val additions: Int,
    val deletions: Int,
    val committers: List<Committer>,
    /** False when there were more commits than the app asked for. */
    val isComplete: Boolean,
)

internal fun summarize(branch: String, commits: List<PulseCommit>, isComplete: Boolean): PulseCommits {
    val own = commits.filterNot { it.isMerge }
    val committers = own.groupBy { it.login ?: it.name ?: "Unknown" }.map { (name, commits) ->
        Committer(name, commits.first().login, commits.first().avatarUrl, commits.size)
    }
    return PulseCommits(
        branch = branch,
        commits = own.size,
        additions = own.sumOf { it.additions },
        deletions = own.sumOf { it.deletions },
        committers = committers.sortedByDescending { it.commits },
        isComplete = isComplete,
    )
}
