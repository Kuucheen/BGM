package io.github.kuucheen.bettergithub.feature.insights

import io.github.kuucheen.bettergithub.feature.insights.advisories.AdvisoryForm
import io.github.kuucheen.bettergithub.feature.insights.advisories.CvssMetric
import io.github.kuucheen.bettergithub.feature.insights.advisories.ProductForm
import io.github.kuucheen.bettergithub.feature.insights.advisories.cvssMetrics
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertFilter
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertKind
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertSort
import io.github.kuucheen.bettergithub.feature.insights.alerts.Cvss
import io.github.kuucheen.bettergithub.feature.insights.alerts.CvssSeverities
import io.github.kuucheen.bettergithub.feature.insights.alerts.SecretLocation
import io.github.kuucheen.bettergithub.feature.insights.alerts.Severity
import io.github.kuucheen.bettergithub.feature.insights.alerts.Unavailable
import io.github.kuucheen.bettergithub.feature.insights.alerts.file
import io.github.kuucheen.bettergithub.feature.insights.alerts.percent
import io.github.kuucheen.bettergithub.feature.insights.alerts.place
import io.github.kuucheen.bettergithub.feature.insights.alerts.stateChange
import io.github.kuucheen.bettergithub.feature.insights.alerts.unavailable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecurityLogicTest {
    @Test
    fun filtersBecomeParameters() {
        assertEquals(
            listOf<Pair<String, Any?>>("state" to "open", "sort" to "created", "direction" to "desc"),
            AlertFilter().parameters(AlertKind.Dependabot),
        )
        assertEquals(
            listOf<Pair<String, Any?>>("state" to "closed", "sort" to "updated", "direction" to "asc", "severity" to "medium"),
            AlertFilter(
                isOpen = false, severity = Severity.Medium, sort = AlertSort.LeastRecentlyUpdated,
            ).parameters(AlertKind.CodeScanning),
        )
    }

    @Test
    fun secretsAreNeverRequested() {
        assertTrue("hide_secret" to true in AlertFilter().parameters(AlertKind.SecretScanning))
    }

    @Test
    fun closingSendsTheFieldsOfTheKind() {
        val risk = AlertKind.Dependabot.reasons.first { it.value == "tolerable_risk" }
        assertEquals(
            """{"state":"dismissed","dismissed_reason":"tolerable_risk","dismissed_comment":"Only used in a script"}""",
            AlertKind.Dependabot.stateChange(risk, " Only used in a script ").toString(),
        )
        val revoked = AlertKind.SecretScanning.reasons.first()
        assertEquals("""{"state":"resolved","resolution":"revoked"}""", AlertKind.SecretScanning.stateChange(revoked).toString())
        assertEquals("""{"state":"open"}""", AlertKind.CodeScanning.stateChange(null).toString())
    }

    @Test
    fun errorsTellWhyThereAreNoAlerts() {
        assertEquals(Unavailable.TurnedOff, GitHubException.Forbidden("Dependabot alerts are disabled for this repository.").unavailable())
        assertEquals(Unavailable.TurnedOff, GitHubException.NotFound("Secret scanning is disabled on this repository.").unavailable())
        assertEquals(Unavailable.TurnedOff, GitHubException.Forbidden("Code scanning is not enabled for this repository.").unavailable())
        assertEquals(Unavailable.NoAnalysis, GitHubException.NotFound("no analysis found").unavailable())
        assertEquals(Unavailable.NoAccess, GitHubException.Forbidden("You are not authorized to perform this operation.").unavailable())
        assertNull(GitHubException.Forbidden("Resource not accessible", setOf("security_events")).unavailable())
        assertNull(GitHubException.Server(500).unavailable())
    }

    @Test
    fun vectorsAreExplained() {
        val metrics = cvssMetrics("CVSS:3.1/AV:N/AC:L/PR:N/UI:R/S:C/C:H/I:L/A:N")
        assertEquals(8, metrics.size)
        assertEquals(CvssMetric("Attack vector", "Network"), metrics.first())
        assertTrue(CvssMetric("User interaction", "Required") in metrics)
        val version4 = cvssMetrics("CVSS:4.0/AV:N/AC:L/AT:P/PR:N/UI:P/VC:N/VI:L/VA:N/SC:N/SI:N/SA:N/E:X")
        assertEquals(11, version4.size)
        assertTrue(CvssMetric("User interaction", "Passive") in version4)
    }

    @Test
    fun newestRatingWins() {
        val old = Cvss("CVSS:3.1/AV:N", 7.5)
        assertEquals(old, CvssSeverities(old, Cvss(null, 0.0)).best)
        assertEquals(4.0, CvssSeverities(old, Cvss("CVSS:4.0/AV:N", 4.0)).best?.score)
    }

    @Test
    fun percentagesAreShort() = assertEquals(listOf("4.2%", "12%", "0%"), listOf(0.0423, 0.12, 0.0002).map(::percent))

    @Test
    fun secretsInCommitsOpenTheFile() {
        val repo = RepoId("octocat", "hello")
        val commit = GitHubClient.json.decodeFromString<SecretLocation>(
            """{"type":"commit","details":{"path":"config/app.yml","start_line":12.0,"end_line":12.0,"commit_sha":"abc"}}""",
        )
        assertEquals("config/app.yml:12", commit.place)
        assertEquals(Route.File(repo, "abc", "config/app.yml", 12, 12), commit.file(repo))
        val issue = GitHubClient.json.decodeFromString<SecretLocation>("""{"type":"issue_body","details":{"html_url":"https://github.com/octocat/hello/issues/3"}}""")
        assertEquals("octocat/hello/issues/3", issue.place)
        assertNull(issue.file(repo))
    }

    @Test
    fun reportsLeaveOutWhatIsEmpty() {
        val form = AdvisoryForm(summary = " Title ", description = "Text", severity = Severity.High)
        assertEquals("""{"summary":"Title","description":"Text","severity":"high"}""", form.toJson(isDraft = false).toString())
        assertEquals("""{"summary":"Title","description":"Text","severity":"high","vulnerabilities":[]}""", form.toJson(isDraft = true).toString())
        val rated = form.copy(cvssVector = "CVSS:3.1/AV:N", products = listOf(ProductForm("npm", "example", "< 2", "2.0")))
        assertEquals(
            """{"summary":"Title","description":"Text","cvss_vector_string":"CVSS:3.1/AV:N","vulnerabilities":[""" +
                """{"package":{"ecosystem":"npm","name":"example"},"vulnerable_version_range":"< 2","patched_versions":"2.0"}]}""",
            rated.toJson(isDraft = false).toString(),
        )
    }

    @Test
    fun theOutlineAloneIsNoReport() {
        assertFalse(AdvisoryForm(summary = "Title").isComplete)
        assertTrue(AdvisoryForm(summary = "Title", description = "It breaks").isComplete)
        assertFalse(AdvisoryForm().hasChanges)
    }
}
