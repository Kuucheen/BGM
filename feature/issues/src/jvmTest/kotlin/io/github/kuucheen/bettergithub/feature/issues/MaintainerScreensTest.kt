package io.github.kuucheen.bettergithub.feature.issues

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.issues.create.ExtrasCard
import io.github.kuucheen.bettergithub.feature.issues.create.IssueExtras
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelEditor
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelsModel
import io.github.kuucheen.bettergithub.feature.issues.list.IssueItem
import io.github.kuucheen.bettergithub.feature.issues.list.IssueListModel
import io.github.kuucheen.bettergithub.feature.issues.list.IssueListStart
import io.github.kuucheen.bettergithub.feature.issues.list.IssueQuery
import io.github.kuucheen.bettergithub.feature.issues.list.IssueRow
import io.github.kuucheen.bettergithub.feature.issues.list.SelectionBar
import io.github.kuucheen.bettergithub.feature.issues.list.SubIssueProgress
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestoneEditor
import kotlin.test.Test
import kotlin.time.Instant
import org.koin.dsl.module

/** Screenshots of what only people with a role in a repository get to see, and of the viewer's own issues. */
@OptIn(ExperimentalTestApi::class)
class MaintainerScreensTest {
    private val repo = RepoId("octo", "app")
    private val github = FakeGitHub(
        """{"data":{"search":{"issueCount":0,"pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[]},"open":{"issueCount":0},"closed":{"issueCount":12}}}""",
    )

    private fun show(name: String, theme: PrimerThemeName, prepare: ScreenTestScope.() -> Unit = {}, content: @Composable () -> Unit) {
        val feature = Feature(module { }, entries = { entry<Route.Labels> { Box(Modifier.padding(16.dp)) { content() } } })
        screenTest(Route.Labels(repo), feature, theme = theme) {
            waitForContent()
            prepare()
            waitForContent()
            screenshot(name)
        }
    }

    @Test
    fun labelEditor() = show("label-editor", PrimerThemeName.Dark) {
        LabelEditor(null, remember { LabelsModel(repo, github.client) }, onSave = {}, onDismiss = {})
    }

    @Test
    fun milestoneEditor() = show("milestone-editor", PrimerThemeName.Light, { compose.onNodeWithText("Choose a date").performClick() }) {
        MilestoneEditor(null, saving = false, onSave = {}, onDismiss = {})
    }

    @Test
    fun extras() = show("new-issue-extras", PrimerThemeName.Dark) {
        var extras by remember { mutableStateOf(
            IssueExtras(labels = listOf(LabelUi("1", "bug", "d73a4a"), LabelUi("2", "good first issue", "7057ff"))),
        ) }
        ExtrasCard(repo, extras) { extras = it }
    }

    @Test
    fun selection() = show("list-selection", PrimerThemeName.Dark) {
        val issues = listOf(issue(1, "Crash when opening a very long title that doesn't fit into a single line"), issue(2, "Add dark mode"))
        val model = remember { IssueListModel(IssueListStart(repo, IssueQuery.Default), github.client) }
        Column {
            issues.forEach { IssueRow(it, onClick = {}, onLongClick = null, showRepo = false, selected = it.subject.number == 1) }
            SelectionBar(issues.take(1), model)
        }
    }

    private fun issue(number: Int, title: String) = IssueItem(
        subject = LinkedSubject("$number", repo, number, title, "", SubjectState.IssueOpen, isPullRequest = false),
        author = "octocat",
        createdAt = Instant.parse("2026-03-05T12:00:00Z"),
        closedAt = null,
        labels = listOf(LabelUi("1", "bug", "d73a4a")),
        assignees = emptyList(),
        commentCount = 3,
        subIssues = SubIssueProgress(2, 5),
    )

    @Test
    fun myIssues() = screenTest(Route.MyIssues(), issuesFeature, extraModule = module { single<GitHubClient> { github.client } }) {
        waitForContent()
        screenshot("my-issues-empty")
    }
}
