package io.github.kuucheen.bettergithub.feature.issues

import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

class IssuesScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val react = RepoId("primer", "react")

    @Test
    fun list() = liveScreenTest(Route.Issues(cli), issuesFeature) {
        waitForContent()
        screenshot("list")
    }

    @Test
    fun filteredList() = liveScreenTest(Route.Issues(react, "is:issue state:closed label:react"), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("list-filtered")
    }

    @Test
    fun longIssue() = liveScreenTest(Route.Issue(cli, 326), issuesFeature, heightDp = 1500) {
        waitForContent()
        screenshot("issue-long")
    }

    @Test
    fun linkedComment() = liveScreenTest(Route.Issue(cli, 326, commentId = 694676958), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("issue-linked-comment")
    }

    @Test
    fun milestone() = liveScreenTest(Route.Milestones(RepoId("square", "okio")), issuesFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("milestones")
    }
}
