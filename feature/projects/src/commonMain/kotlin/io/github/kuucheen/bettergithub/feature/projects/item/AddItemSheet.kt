package io.github.kuucheen.bettergithub.feature.projects.item

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindByUrlQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindContentQuery
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner
import io.github.kuucheen.bettergithub.feature.projects.project.NewItem
import io.github.kuucheen.bettergithub.feature.projects.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.projects.shared.rememberSearch
import io.github.kuucheen.bettergithub.feature.projects.shared.searchScope
import kotlinx.datetime.number

/** Adds a draft, a new issue, or an existing issue or pull request found by text, number or link. */
@Composable
internal fun AddItemSheet(project: Project, target: String?, onAdd: (NewItem, onEnd: (Boolean) -> Unit) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var choosingRepository by remember { mutableStateOf(false) }
    val found = rememberSearch(text, project.id) { findContent(it, project) }
    val title = text.trim()
    var isAdding by remember { mutableStateOf(false) }
    val add = { item: NewItem ->
        if (!isAdding) {
            isAdding = true
            // Stays open until it worked, so that the title isn't lost.
            onAdd(item) { worked ->
                isAdding = false
                if (worked) onDismiss()
            }
        }
    }
    BottomSheet(onDismiss, if (target == null) "Add item" else "Add item to $target") {
        TextInput(
            text,
            { text = it },
            Modifier.fillMaxWidth().padding(16.dp),
            placeholder = "Title, #number or link",
            leadingIcon = Octicons.Plus16,
            trailing = if (isAdding) ({ Spinner(Modifier.padding(end = 12.dp), size = 16.dp) }) else null,
            enabled = !isAdding,
            imeAction = ImeAction.Done,
            onSubmit = { if (title.isNotEmpty() && !isGitHubLink(title)) add(NewItem.Draft(title)) },
        )
        if (title.isNotEmpty() && !isGitHubLink(title)) {
            ActionListItem("Create a draft", description = title, icon = Octicons.IssueDraft16, onClick = { add(NewItem.Draft(title)) })
            ActionListItem("Create an issue…", description = title, icon = Octicons.IssueOpened16, onClick = { choosingRepository = true })
        }
        SectionHeader(if (title.isEmpty()) "Recently updated" else "Issues and pull requests")
        val error = found.error
        when {
            found.loading && found.items.isEmpty() -> Spinner(Modifier.padding(24.dp).align(Alignment.CenterHorizontally), 24.dp)
            error != null || found.items.isEmpty() ->
                Text(error ?: "Nothing found", Modifier.padding(16.dp), color = PrimerTheme.colors.foreground.muted)
            else -> found.items.forEach { subject ->
                ActionListItem(
                    onClick = { add(NewItem.Existing(subject.id)) },
                    leading = { StateIcon(subject.state) },
                ) {
                    Text(titleText(subject.title), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${subject.repo}#${subject.number}",
                        style = PrimerTheme.typography.caption,
                        color = PrimerTheme.colors.foreground.muted,
                    )
                }
            }
        }
    }
    if (choosingRepository) {
        RepositoryPicker("Create issue in", project.summary.owner, project.repositories, { repo ->
            add(NewItem.NewIssue(repo.id, title, ""))
        }, { choosingRepository = false })
    }
}

private val gitHubLink = Regex("https?://\\S+/(issues|pull)/\\d+\\S*")

internal fun isGitHubLink(text: String): Boolean = gitHubLink.matches(text)

private suspend fun GitHubClient.findContent(text: String, project: Project): List<LinkedSubject> {
    if (isGitHubLink(text)) {
        val address = text.substringBefore('#').substringBefore('?')
        return listOfNotNull(query(FindByUrlQuery(address)).resource?.onNode?.subjectReference?.toUi())
    }
    return query(FindContentQuery(contentQuery(text, project.repositories, project.summary.owner))).search.nodes.orEmpty()
        .mapNotNull { it?.subjectReference?.toUi() }
}

/** Searches the repositories linked to the project, or everything of its owner when there are none. */
internal fun contentQuery(text: String, repositories: List<LinkedRepo>, owner: ProjectOwner): String {
    val scope = repositories.take(MAX_REPOSITORIES).joinToString(" ") { "repo:${it.repo}" }.ifEmpty { owner.searchScope }
    return "$scope sort:updated-desc " + text.removePrefix("#").ifEmpty { "is:open" }
}

/** Longer queries are refused. */
private const val MAX_REPOSITORIES = 5
