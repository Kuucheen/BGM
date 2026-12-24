package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test

private class LiveModel(query: LiveSubjectQuery, repo: RepoId, number: Int, github: GitHubClient, drafts: DraftStore) : ScreenModel() {
    val subject = freshLoader { github.query(query) }
    val comments = commentController(github) { id, change ->
        subject.update {
            it.copy(body = if (it.body.id == id) change(it.body) ?: it.body else it.body, timeline = it.timeline.changeComment(id, change))
        }
    }
    val metadata = metadataController(github) { change -> subject.update { it.copy(metadata = change(it.metadata)) } }
    val composer = composerState(drafts, "$repo#$number")
}

private val liveFeature = Feature(
    module = module { viewModel { parameters -> LiveModel(parameters.get(), parameters.get(), parameters.get(), get(), get()) } },
    entries = {
        entry<Route.Issue> { LiveScreen(it.repo, it.number, SubjectKind.Issue) }
        entry<Route.Pull> { LiveScreen(it.repo, it.number, SubjectKind.PullRequest) }
        entry<Route.Labels> { LabelPicker(it.repo, listOf(LabelUi("own", "selected", "0e8a16")), {}, {}) }
        entry<Route.Milestones> { FixtureScreen(koinInject()) }
    },
)

@Composable
private fun LiveScreen(repo: RepoId, number: Int, kind: SubjectKind) {
    val model = koinViewModel<LiveModel> { parametersOf(LiveSubjectQuery(repo, number, kind), repo, number) }
    ShowMessages(model)
    Column {
        TopBar("$repo #$number", onBack = {})
        LoadContent(model.subject, Modifier.weight(1f)) { subject ->
            val conversation = Conversation(repo, model.comments, subject.body.author.login, onQuote = model.composer::quote)
            LazyColumn(state = rememberLazyListState()) {
                item {
                    SubjectHeader(
                        subject.title,
                        number,
                        subject.state,
                        subject.body.author,
                        subject.body.createdAt,
                        labels = subject.metadata.labels,
                    )
                }
                item { MetadataSection(subject.metadata, model.metadata, subject.title, Modifier.padding(horizontal = TIMELINE_PADDING)) }
                item { TimelineCard { CommentCard(subject.body, conversation) } }
                timeline(subject.timeline.grouped(), conversation)
            }
        }
        CommentComposer(model.composer, onSend = {}, repo = repo) { Button("Close issue", onClick = {}) }
    }
}

@Composable
private fun FixtureScreen(github: GitHubClient) {
    val scope = rememberCoroutineScope()
    val controller = remember { CommentController(CommentActions(github), scope, {}) { _, _ -> } }
    LazyColumn { timeline(Fixtures.timeline, Conversation(Fixtures.repo, controller, "octocat", onQuote = {})) }
}

@OptIn(ExperimentalTestApi::class)
class ConversationLiveTest {
    private val cli = RepoId("cli", "cli")

    private fun ScreenTestScope.scrollTo(index: Int) {
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
        waitForContent()
    }

    @Test
    fun issue() = liveScreenTest(Route.Issue(cli, 326), liveFeature) {
        waitForContent()
        screenshot("issue")
        scrollTo(14)
        compose.onNodeWithText("Leave a comment").performClick()
        waitForContent()
        compose.onNode(hasSetTextAction()).performTextInput("I can **reproduce** this.")
        waitForContent()
        screenshot("issue-composer")
    }

    @Test
    fun pull() = liveScreenTest(Route.Pull(cli, 10621), liveFeature, theme = PrimerThemeName.Light, heightDp = 1500) {
        waitForContent()
        scrollTo(14)
        screenshot("pull-timeline")
    }

    @Test
    fun metadata() = liveScreenTest(Route.Pull(cli, 13541), liveFeature, heightDp = 1500) {
        waitForContent()
        compose.onNodeWithText("No one assigned", substring = true).performClick()
        waitForContent()
        screenshot("pull-metadata")
    }

    @Test
    fun labelPicker() = liveScreenTest(Route.Labels(cli), liveFeature) {
        waitForContent()
        screenshot("label-picker")
    }

    @Test
    fun everyKindOfEntry() = liveScreenTest(Route.Milestones(Fixtures.repo), liveFeature, theme = PrimerThemeName.Light, heightDp = 1250) {
        waitForContent()
        screenshot("fixtures")
        compose.onAllNodesWithContentDescription("Comment actions")[0].performClick()
        waitForContent()
        screenshot("fixtures-menu")
    }
}
