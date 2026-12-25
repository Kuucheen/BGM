package io.github.kuucheen.bettergithub.feature.insights

import io.github.kuucheen.bettergithub.feature.insights.graphs.ContributorStats
import io.github.kuucheen.bettergithub.feature.insights.graphs.Metric
import io.github.kuucheen.bettergithub.feature.insights.graphs.Period
import io.github.kuucheen.bettergithub.feature.insights.graphs.condensed
import io.github.kuucheen.bettergithub.feature.insights.graphs.contributions
import io.github.kuucheen.bettergithub.feature.insights.graphs.countsLines
import io.github.kuucheen.bettergithub.feature.insights.project.Ecosystem
import io.github.kuucheen.bettergithub.feature.insights.project.SbomResponse
import io.github.kuucheen.bettergithub.feature.insights.project.toDependencies
import io.github.kuucheen.bettergithub.feature.insights.pulse.PulseCommit
import io.github.kuucheen.bettergithub.feature.insights.pulse.PulsePeriod
import io.github.kuucheen.bettergithub.feature.insights.pulse.PulseSearches
import io.github.kuucheen.bettergithub.feature.insights.pulse.summarize
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant

class InsightsLogicTest {
    private fun person(login: String?, vararg commits: Long) = ContributorStats(
        login?.let { ContributorStats.Author(it, "") },
        commits.mapIndexed { index, count -> ContributorStats.Week(1797724800L + index * 604_800, c = count) },
    )

    @Test
    fun contributorsAreRankedWithinThePeriod() {
        val stats = listOf(person("early", 50, 0, 0, 0, 0, 0), person("late", 0, 1, 0, 0, 0, 2), person(null, 0, 0, 0, 0, 0, 4))
        val all = stats.contributions(Period.All, Metric.Commits)
        assertEquals(listOf("early", "late"), all.contributors.map { it.author.login })
        assertEquals(50, all.max)
        val month = stats.contributions(Period.Month, Metric.Commits)
        assertEquals(listOf("late"), month.contributors.map { it.author.login })
        assertEquals(listOf(1L, 0L, 0L, 0L, 6L), month.weeks.map { it.counts.single() })
        assertFalse(stats.countsLines)
    }

    @Test
    fun smallChartsKeepTheSum() {
        val values = List(730) { 1L }.condensed()
        assertEquals(730, values.sum())
        assertEquals(92, values.size)
        assertEquals(emptyList(), emptyList<Long>().condensed())
    }

    @Test
    fun pulseLeavesOutMerges() {
        val commits = listOf(
            PulseCommit("a", "A", null, 10, 1, isMerge = false),
            PulseCommit("b", "B", null, 5, 2, isMerge = false),
            PulseCommit("b", "B", null, 5, 2, isMerge = false),
            PulseCommit("a", "A", null, 999, 999, isMerge = true),
            PulseCommit(null, "Without account", null, 1, 0, isMerge = false),
        )
        val summary = summarize("main", commits, isComplete = true)
        assertEquals(4, summary.commits)
        assertEquals(21, summary.additions)
        assertEquals(listOf("b" to 2, "a" to 1, "Without account" to 1), summary.committers.map { it.name to it.commits })
    }

    @Test
    fun pulseSearchesWithinWholeHours() {
        val since = PulsePeriod.Week.start(Instant.parse("2026-03-10T14:35:20Z"))
        assertEquals("is:pr is:merged merged:>=2026-03-03T14:00:00Z", PulseSearches(since).mergedPulls)
    }

    @Test
    fun participationEndsToday() {
        val weeks = Participation(listOf(1, 2, 3)).toWeeks(LocalDate(2026, 3, 21))
        assertEquals(LocalDate(2026, 3, 1), weeks.first().start)
        assertEquals(LocalDate(2026, 3, 15), weeks.last().start)
    }

    @Test
    fun dependenciesAreReadFromTheSbom() {
        val text = """{"sbom":{"SPDXID":"SPDXRef-DOCUMENT","packages":[
            {"name":"octocat/hello","SPDXID":"root","versionInfo":"main"},
            {"name":"react","SPDXID":"npm-react","versionInfo":"19.0.0","licenseConcluded":"MIT",
             "externalRefs":[{"referenceCategory":"PACKAGE-MANAGER","referenceType":"purl","referenceLocator":"pkg:npm/react@19.0.0"}]},
            {"name":"actions/checkout","SPDXID":"action","licenseDeclared":"NOASSERTION","externalRefs":[{"referenceLocator":"pkg:githubactions/actions/checkout@v4"}]}],
            "relationships":[
            {"spdxElementId":"npm-react","relatedSpdxElement":"other","relationshipType":"DEPENDS_ON"},
            {"spdxElementId":"root","relatedSpdxElement":"npm-react","relationshipType":"DEPENDS_ON"},
            {"spdxElementId":"SPDXRef-DOCUMENT","relatedSpdxElement":"root","relationshipType":"DESCRIBES"}]}}"""
        val dependencies = GitHubClient.json.decodeFromString<SbomResponse>(text).sbom.toDependencies()
        assertEquals(listOf("react", "actions/checkout"), dependencies.map { it.name })
        val (react, checkout) = dependencies
        assertEquals(listOf(true, false), dependencies.map { it.isDirect })
        assertEquals("19.0.0" to "MIT", react.version to react.license)
        assertEquals("https://www.npmjs.com/package/react", react.url)
        assertEquals(Ecosystem.Actions, checkout.ecosystem)
        assertNull(checkout.license)
    }

    @Test
    fun packagesLeadToTheirPages() {
        assertEquals("https://github.com/cli/go-gh", Ecosystem.Go.page("github.com/cli/go-gh/v2"))
        assertEquals("https://pkg.go.dev/golang.org/x/text", Ecosystem.Go.page("golang.org/x/text"))
        assertEquals("https://central.sonatype.com/artifact/com.squareup.okio/okio", Ecosystem.Maven.page("com.squareup.okio:okio"))
        assertEquals("https://github.com/github/codeql-action", Ecosystem.Actions.page("github/codeql-action/init"))
    }
}
