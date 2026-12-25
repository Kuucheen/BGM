package io.github.kuucheen.bettergithub.feature.discussions.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.conversation.form.FormFields
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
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
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.discussions.CategoryEmoji
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.list.DiscussionItem
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun NewDiscussionScreen(route: Route.NewDiscussion) {
    val model = koinViewModel<NewDiscussionModel> { parametersOf(route) }
    val navigator = LocalNavigator.current
    val state by model.options.state.collectAsStateWithLifecycle()
    val draft by model.draft.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val options = state.valueOrNull
    val current = draft
    ShowMessages(model)
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = current != null,
        onBackCompleted = model::chooseCategory,
    )
    Column {
        TopBar("New discussion", subtitle = "${route.repo}", onBack = if (current != null) model::chooseCategory else navigator::back) {
            if (options != null && current != null) {
                Button(
                    text = "Start",
                    onClick = { model.create(current, options, navigator::replace) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    variant = ButtonVariant.Primary,
                    enabled = current.title.isNotBlank(),
                    loading = NewDiscussionModel.CREATE in running,
                )
            }
        }
        LoadContent(model.options, Modifier.weight(1f)) { loaded ->
            when {
                !loaded.canCreate -> Blankslate(
                    "You can't start discussions here",
                    description = "Discussions are turned off or the repository is archived.",
                    icon = Octicons.CommentDiscussion24,
                )
                current == null ->
                    CategoryChooser(loaded.categories, pollPage = navigator.webUrl(route), onChoose = { model.open(it, loaded) })
                else -> DiscussionEditor(current, model)
            }
        }
    }
}

@Composable
private fun CategoryChooser(categories: List<CategoryUi>, pollPage: String?, onChoose: (CategoryUi) -> Unit) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
        Text("Select a discussion category", Modifier.padding(16.dp), style = PrimerTheme.typography.titleMedium)
        Divider()
        categories.forEach { category ->
            ActionListItem(
                onClick = { if (category.isForPolls) pollPage?.let(navigator::openInBrowser) else onChoose(category) },
                leading = { CategoryEmoji(category.emoji, size = 28.dp) },
                trailing = { Octicon(if (category.isForPolls) Octicons.LinkExternal16 else Octicons.ChevronRight16, null, tint = muted) },
            ) {
                Text(category.name, style = PrimerTheme.typography.titleSmall)
                category.description?.let {
                    Text(it, Modifier.padding(top = 2.dp), style = PrimerTheme.typography.bodySmall, color = muted)
                }
                if (category.isAnswerable) IconText("Answers enabled", Octicons.CheckCircle16, Modifier.padding(top = 4.dp))
                if (category.isForPolls) IconText("Polls can only be created on github.com", null, Modifier.padding(top = 4.dp))
            }
            Divider()
        }
    }
}

@Composable
private fun DiscussionEditor(draft: DiscussionDraft, model: NewDiscussionModel) {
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
        CategoryBox(draft.category, onChange = model::chooseCategory)
        val titleError = "A title is required".takeIf { draft.showsErrors && draft.title.isBlank() }
        FormField("Discussion title", required = true, error = titleError) {
            TextInput(draft.title, { model.changeTitle(draft, it) }, placeholder = "Title")
        }
        if (similar.isNotEmpty()) SimilarDiscussions(similar)
        if (draft.form == null) {
            val placeholder = if (draft.category.isAnswerable) "Ask a question, start a conversation…" else "Start a conversation…"
            FormField("Write", required = true, error = "A text is required".takeIf { draft.showsErrors && draft.body.isBlank() }) {
                MarkdownEditor(draft.body, draft::changeBody, placeholder = placeholder, repo = repo, minLines = 10)
            }
        } else {
            FormFields(draft.form.elements, draft, repo, rendered)
        }
        if (draft.category.isAnswerable) {
            Banner(
                "You can choose the comment that answers your question. It is shown first then, so that others find it.",
                title = "This is a question",
            )
        }
    }
}

@Composable
private fun CategoryBox(category: CategoryUi, onChange: () -> Unit) {
    BorderBox {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Change category", onClick = onChange).heightIn(min = 48.dp).padding(12.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            CategoryEmoji(category.emoji, size = 24.dp)
            Column(Modifier.weight(1f)) {
                Text(category.name, style = PrimerTheme.typography.titleSmall)
                category.description?.let {
                    Text(
                        it,
                        style = PrimerTheme.typography.caption,
                        color = PrimerTheme.colors.foreground.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Octicon(Octicons.Pencil16, null, tint = PrimerTheme.colors.foreground.muted)
        }
    }
}

/** Shown while typing the title, so that nobody asks the same thing twice. */
@Composable
private fun SimilarDiscussions(discussions: List<DiscussionItem>) {
    val navigator = LocalNavigator.current
    BorderBox(header = { Text("Similar discussions", style = PrimerTheme.typography.titleSmall) }) {
        discussions.forEach { discussion ->
            ActionListItem(
                onClick = { navigator.navigate(discussion.route) },
                leading = { CategoryEmoji(discussion.category.emoji) },
                verticalAlignment = Alignment.Top,
            ) {
                Text(titleText(discussion.title), style = PrimerTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (discussion.isAnswered) IconText("Answered", Octicons.CheckCircleFill16, color = PrimerTheme.colors.foreground.success)
            }
        }
    }
}
