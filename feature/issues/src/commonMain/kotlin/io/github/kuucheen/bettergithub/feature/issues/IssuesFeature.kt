package io.github.kuucheen.bettergithub.feature.issues

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.issues.create.NewIssueModel
import io.github.kuucheen.bettergithub.feature.issues.create.NewIssueScreen
import io.github.kuucheen.bettergithub.feature.issues.detail.IssueModel
import io.github.kuucheen.bettergithub.feature.issues.detail.IssueScreen
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelsModel
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelsScreen
import io.github.kuucheen.bettergithub.feature.issues.list.IssueListModel
import io.github.kuucheen.bettergithub.feature.issues.list.IssuesScreen
import io.github.kuucheen.bettergithub.feature.issues.list.MyIssuesScreen
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestoneModel
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestoneScreen
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestonesModel
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestonesScreen
import io.ktor.http.parameters
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Issues, labels and milestones. */
val issuesFeature = Feature(
    module = module {
        viewModel { parameters -> IssueListModel(parameters.get(), get()) }
        viewModel { parameters -> IssueModel(parameters.get(), get(), get()) }
        viewModel { parameters -> NewIssueModel(parameters.get(), get(), get()) }
        viewModel { parameters -> LabelsModel(parameters.get(), get()) }
        viewModel { parameters -> MilestonesModel(parameters.get(), get()) }
        viewModel { parameters -> MilestoneModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Issues> { IssuesScreen(it.repo, it.query) }
        entry<Route.Issue> { IssueScreen(it) }
        entry<Route.MyIssues> { MyIssuesScreen(it.filter) }
        entry<Route.NewIssue> { NewIssueScreen(it) }
        entry<Route.Labels> { LabelsScreen(it.repo) }
        entry<Route.Milestones> { MilestonesScreen(it.repo) }
        entry<Route.Milestone> { MilestoneScreen(it.repo, it.number) }
    },
)
