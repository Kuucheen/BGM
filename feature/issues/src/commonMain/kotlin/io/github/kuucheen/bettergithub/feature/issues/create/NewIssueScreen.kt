package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectRow
import io.github.kuucheen.bettergithub.core.conversation.form.FormFields
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun NewIssueScreen(route: Route.NewIssue, model: NewIssueModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val state by model.options.state.collectAsStateWithLifecycle()
    val draft by model.draft.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val options = state.valueOrNull
    val current = draft
    val canGoBack = current != null && options?.hasChoice == true
    ShowMessages(model)
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = canGoBack, onBackCompleted = model::chooseTemplate,
    )
    Column {
        TopBar("New issue", subtitle = "${route.repo}", onBack = if (canGoBack) model::chooseTemplate else navigator::back) {
            if (options != null && options.canCreate && current != null) {
                Button(
                    text = "Create",
                    onClick = { model.create(current, options) { navigator.replace(it.route) } },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    variant = ButtonVariant.Primary,
                    enabled = current.title.isNotBlank(),
                    loading = NewIssueModel.CREATE in running,
                )
            }
        }
        LoadContent(model.options, Modifier.weight(1f)) { loaded ->
            when {
                !loaded.canCreate -> Blankslate(
                    "You can't open issues here",
                    description = "The repository doesn't accept new issues from you.",
                    icon = Octicons.IssueOpened24,
                )
                current == null -> TemplateChooser(loaded, onChoose = { model.open(it, loaded) })
                else -> IssueEditor(current, loaded, model)
            }
        }
    }
}

@Composable
private fun TemplateChooser(options: NewIssueOptions, onChoose: (IssueTemplate?) -> Unit) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
        options.templates.forEach { Choice(it.name, it.about, Octicons.ChevronRight16) { onChoose(it) } }
        if (options.allowsBlank) Choice("Blank issue", "Create a new issue from scratch", Octicons.ChevronRight16) { onChoose(null) }
        options.links.forEach { Choice(it.name, it.about, Octicons.LinkExternal16) { navigator.openUrl(it.url) } }
    }
}

@Composable
private fun Choice(title: String, about: String, icon: ImageVector, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(onClick = onClick, trailing = { Octicon(icon, null, tint = muted) }) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        if (about.isNotBlank()) Text(about, Modifier.padding(top = 2.dp), style = PrimerTheme.typography.bodySmall, color = muted)
    }
    Divider()
}

@Composable
private fun IssueEditor(draft: IssueDraft, options: NewIssueOptions, model: NewIssueModel) {
    val repo = model.repo
    val similar by model.similar.collectAsStateWithLifecycle()
    val rendered by model.rendered.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        Arrangement.spacedBy(20.dp),
    ) {
        FormField("Add a title", required = true, error = "A title is required".takeIf { draft.showsErrors && draft.title.isBlank() }) {
            TextInput(draft.title, { model.changeTitle(draft, it) }, placeholder = "Title")
        }
        if (similar.isNotEmpty()) SimilarIssues(similar, repo)
        val form = (draft.template as? IssueTemplate.Form)?.form
        if (form == null) {
            FormField("Add a description") {
                MarkdownEditor(draft.body, draft::changeBody, placeholder = "Type your description here…", repo = repo, minLines = 10)
            }
        } else {
            FormFields(form.elements, draft, repo, rendered)
        }
        if (options.canTriage) ExtrasCard(repo, draft.extras) { draft.extras = it }
    }
}

/** Shown while typing the title, so that nobody reports the same thing twice. */
@Composable
private fun SimilarIssues(issues: List<LinkedSubject>, repo: RepoId) {
    BorderBox(header = { Text("Similar issues", style = PrimerTheme.typography.titleSmall) }) {
        issues.forEach { LinkedSubjectRow(it, repo, Modifier.padding(horizontal = 12.dp)) }
    }
}
