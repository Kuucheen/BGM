package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.WorkFilter

/** The entries of "My work". Each leads to a list, and its count is the length of that list. */
enum class WorkItem(val title: String, val icon: ImageVector) {
    Issues("Issues", Octicons.IssueOpened16),
    PullRequests("Pull requests", Octicons.GitPullRequest16),
    ReviewRequests("Review requests", Octicons.Eye16),
    Discussions("Discussions", Octicons.CommentDiscussion16),
    Repositories("Repositories", Octicons.Repo16),
    Organizations("Organizations", Octicons.Organization16),
    Starred("Starred", Octicons.Star16),
    Projects("Projects", Octicons.Table16),
    Codespaces("Codespaces", Octicons.Codespaces16),
    Gists("Gists", Octicons.CodeSquare16),
    CopilotTasks("Copilot tasks", Octicons.Copilot16),
    ;

    fun route(login: String): Route = when (this) {
        Issues -> Route.MyIssues(WorkFilter.Assigned)
        PullRequests -> Route.MyPulls(WorkFilter.Created)
        ReviewRequests -> Route.MyPulls(WorkFilter.ReviewRequested)
        Discussions -> Route.MyDiscussions
        Repositories -> Route.UserRepos(login)
        Organizations -> Route.Organizations(login)
        Starred -> Route.UserStars(login)
        Projects -> Route.UserProjects(login)
        Codespaces -> Route.Codespaces
        Gists -> Route.Gists()
        CopilotTasks -> Route.AgentTasks()
    }
}

val WorkItem.color: Color
    @Composable get() = with(PrimerTheme.colors.foreground) {
        when (this@color) {
            WorkItem.Issues -> success
            WorkItem.PullRequests -> accent
            WorkItem.ReviewRequests -> attention
            WorkItem.Discussions -> done
            WorkItem.Organizations -> severe
            WorkItem.Starred -> attention
            WorkItem.CopilotTasks -> done
            WorkItem.Repositories, WorkItem.Projects, WorkItem.Codespaces, WorkItem.Gists -> muted
        }
    }
