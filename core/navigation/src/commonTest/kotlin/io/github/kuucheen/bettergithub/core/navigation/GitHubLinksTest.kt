package io.github.kuucheen.bettergithub.core.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GitHubLinksTest {
    private val repo = RepoId("cli", "cli")

    private fun assertRoute(expected: Route?, url: String) = assertEquals(expected, GitHubLinks.parse(url), url)

    @Test
    fun peopleAndOrganizations() {
        assertRoute(Route.User("octocat"), "https://github.com/octocat")
        assertRoute(Route.UserStars("octocat"), "https://github.com/octocat?tab=stars")
        assertRoute(Route.OrgPeople("github"), "https://github.com/orgs/github/people")
        assertRoute(Route.Team("github", "docs"), "https://github.com/orgs/github/teams/docs")
        assertRoute(Route.Project("github", 4247, isOrg = true, view = 7), "https://github.com/orgs/github/projects/4247/views/7")
        assertRoute(Route.Project("octocat", 1, isOrg = false), "https://github.com/users/octocat/projects/1")
    }

    @Test
    fun ownWork() {
        assertRoute(Route.MyPulls(WorkFilter.Created), "https://github.com/pulls")
        assertRoute(Route.MyPulls(WorkFilter.ReviewRequested), "https://github.com/pulls/review-requested")
        assertRoute(Route.MyIssues(WorkFilter.Assigned), "https://github.com/issues/assigned")
        assertRoute(null, "https://github.com/issues/something-else")
    }

    @Test
    fun code() {
        assertRoute(Route.Repo(repo), "https://github.com/cli/cli")
        assertRoute(Route.Repo(repo), "https://www.github.com/cli/cli.git")
        assertRoute(Route.Tree(repo, "trunk", "pkg/cmd"), "https://github.com/cli/cli/tree/trunk/pkg/cmd")
        assertRoute(Route.File(repo, "trunk", "go.mod", 3, 9), "https://github.com/cli/cli/blob/trunk/go.mod#L3-L9")
        assertRoute(Route.File(repo, "trunk", "a b.md"), "https://github.com/cli/cli/blob/trunk/a%20b.md")
        assertRoute(Route.File(repo, "trunk", "go.mod"), "https://raw.githubusercontent.com/cli/cli/trunk/go.mod")
        assertRoute(Route.File(repo, "trunk", "go.mod"), "https://raw.githubusercontent.com/cli/cli/refs/heads/trunk/go.mod")
        assertRoute(Route.Tree(repo, "trunk", "src/c++"), "https://github.com/cli/cli/tree/trunk/src/c++")
        assertRoute(Route.Commit(repo, "abc123"), "https://github.com/cli/cli/commit/abc123")
        assertRoute(Route.Compare(repo, "v1", "feature/x"), "https://github.com/cli/cli/compare/v1...feature/x")
        assertRoute(Route.NewPull(repo, "trunk", "feature/x"), "https://github.com/cli/cli/compare/trunk...feature/x?expand=1")
    }

    @Test
    fun issuesAndPulls() {
        assertRoute(Route.Issue(repo, 12, 345), "https://github.com/cli/cli/issues/12#issuecomment-345")
        assertRoute(Route.Issues(repo, "is:open label:bug"), "https://github.com/cli/cli/issues?q=is%3Aopen+label%3Abug")
        assertRoute(Route.Pull(repo, 7, PullTab.Files), "https://github.com/cli/cli/pull/7/files")
        assertRoute(Route.Pull(repo, 7), "https://github.com/cli/cli/pull/7")
        assertRoute(Route.Discussion(repo, 5, 99), "https://github.com/cli/cli/discussions/5#discussioncomment-99")
    }

    @Test
    fun actionsAndReleases() {
        assertRoute(Route.Job(repo, 1, 2), "https://github.com/cli/cli/actions/runs/1/job/2")
        assertRoute(Route.WorkflowRun(repo, 1, 3), "https://github.com/cli/cli/actions/runs/1/attempts/3")
        assertRoute(Route.Release(repo, "v2.0"), "https://github.com/cli/cli/releases/tag/v2.0")
        assertRoute(null, "https://github.com/cli/cli/releases/download/v2.0/gh.tar.gz")
    }

    @Test
    fun gists() {
        assertRoute(Route.Gist("aa5a315d61ae9438b18d"), "https://gist.github.com/octocat/aa5a315d61ae9438b18d")
        assertRoute(Route.Gists("octocat"), "https://gist.github.com/octocat")
    }

    @Test
    fun commentsOfPullRequests() {
        assertRoute(Route.Pull(repo, 3, commentId = 7), "https://github.com/cli/cli/pull/3#issuecomment-7")
        assertRoute(Route.Pull(repo, 3, commentId = 7), "https://github.com/cli/cli/pull/3#discussion_r7")
        assertRoute(Route.Pull(repo, 3, commentId = 7), "https://github.com/cli/cli/pull/3#pullrequestreview-7")
        assertRoute(Route.Pull(repo, 3, commentId = 7), "https://github.com/cli/cli/pull/3/files#r7")
        assertRoute(Route.Pull(repo, 3, PullTab.Files), "https://github.com/cli/cli/pull/3/files#diff-a1b2")
    }

    @Test
    fun pagesInsideOfScreens() {
        assertRoute(Route.Security(repo, "dependabot/5"), "https://github.com/cli/cli/security/dependabot/5")
        assertRoute(Route.Security(repo), "https://github.com/cli/cli/security")
        assertRoute(Route.Insights(repo, "graphs/traffic"), "https://github.com/cli/cli/graphs/traffic")
        assertRoute(Route.RepoSettings(repo, "hooks/12"), "https://github.com/cli/cli/settings/hooks/12")
        assertRoute(Route.OrgSettings("cli", "secrets/actions"), "https://github.com/organizations/cli/settings/secrets/actions")
        assertRoute(Route.Billing, "https://github.com/settings/billing/summary")
        assertRoute(Route.CopilotSpace("octocat", 2), "https://github.com/copilot/spaces/octocat/2")
    }

    @Test
    fun everythingElseIsLeftToTheBrowser() {
        assertRoute(null, "https://example.com/cli/cli")
        assertRoute(null, "https://github.com/marketplace/actions/checkout")
        assertRoute(null, "https://github.com/pricing")
        assertRoute(null, "https://github.com/organizations/new")
        assertNull(GitHubLinks.parse("https://git.example.com/cli/cli"))
        assertEquals(Route.Repo(repo), GitHubLinks.parse("https://git.example.com/cli/cli", "git.example.com"))
    }

    @Test
    fun webPathsLeadBackToTheSameScreen() {
        listOf(
            Route.Tree(repo, "trunk", "pkg"), Route.File(repo, "trunk", "go.mod", 3, 9), Route.Issue(repo, 1, 2),
            Route.Pull(repo, 3, PullTab.Checks), Route.Job(repo, 1, 2), Route.Release(repo, "v1"), Route.Team("github", "docs"),
            Route.File(repo, "v1#2", "docs/100% C++?.md", 1), Route.Release(repo, "v1.0+build 2"), Route.Commits(repo, "fix#1", "a b/c"),
            Route.Compare(repo, "a", "b"), Route.Compare(repo, "a#1", "octocat:b"), Route.Milestone(repo, 3), Route.Search("a b&c", null), Route.Topic("kotlin"),
            Route.Insights(repo, "network/dependencies"), Route.Security(repo, "policy"),
        ).forEach { assertRoute(it, "https://github.com/${it.webPath}") }
    }
}
