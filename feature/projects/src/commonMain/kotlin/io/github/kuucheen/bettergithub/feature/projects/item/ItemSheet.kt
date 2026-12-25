package io.github.kuucheen.bettergithub.feature.projects.item

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.route
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.projects.api.ItemText
import io.github.kuucheen.bettergithub.feature.projects.board.ItemIcon
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ofType
import io.github.kuucheen.bettergithub.feature.projects.project.ItemsController
import io.github.kuucheen.bettergithub.feature.projects.shared.FieldValueView
import io.github.kuucheen.bettergithub.feature.projects.shared.icon
import kotlinx.datetime.number

/** Everything about one item, with all its fields to change. */
@Composable
internal fun ItemSheet(item: ProjectItem, project: Project, items: ItemsController, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    var editing by remember { mutableStateOf<ProjectField?>(null) }
    BottomSheet(onDismiss) {
        Header(item, project, items, onEditTitle = { editing = project.fields.ofType(FieldType.TITLE) }, onDismiss)
        item.route?.let { route ->
            Button(
                if (item.kind == ItemKind.Pull) "Open pull request" else "Open issue",
                {
                    onDismiss()
                    navigator.navigate(route)
                },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                trailingIcon = Octicons.ArrowRight16,
            )
        }
        if (item.kind != ItemKind.Redacted) {
            Divider(Modifier.padding(top = 8.dp))
            project.fields.filter { it.isShownFor(item) }.forEach { field ->
                val isEditable = project.canUpdate && item.canEdit(field)
                if (isEditable || item.valueOf(field) != null) FieldRow(item, field, if (isEditable) ({ editing = field }) else null)
            }
            Divider()
            Description(item, items, canEdit = project.canUpdate)
        }
    }
    editing?.let { field -> FieldEditor(item, field, { items.setValue(item, field, it) }, { editing = null }) }
}

private fun ProjectField.isShownFor(item: ProjectItem): Boolean = when (type) {
    FieldType.TITLE -> false
    FieldType.REPOSITORY, FieldType.REVIEWERS, FieldType.LINKED_PULL_REQUESTS -> item.kind != ItemKind.Draft
    else -> true
}

@Composable
private fun Header(item: ProjectItem, project: Project, items: ItemsController, onEditTitle: () -> Unit, onDismiss: () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.kind == ItemKind.Redacted) ItemIcon(item) else StateLabel(item.state)
            Text(
                if (item.repo == null) "" else "${item.repo}#${item.number}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ItemMenu(item, project, items, onEditTitle, onDismiss)
        }
        Text(titleText(item.title), Modifier.padding(end = 12.dp), style = PrimerTheme.typography.titleMedium)
    }
}

@Composable
private fun FieldRow(item: ProjectItem, field: ProjectField, onEdit: (() -> Unit)?) {
    val value = item.valueOf(field)
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        Modifier.fillMaxWidth().clickable(enabled = onEdit != null, onClickLabel = "Edit", onClick = { onEdit?.invoke() })
            .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Row(Modifier.width(136.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Octicon(field.icon, null, tint = muted)
            Text(field.name, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.weight(1f)) {
            if (value != null) {
                FieldValueView(field, value, singleLine = false)
            } else {
                Text(
                    "Add ${field.name.lowercase()}…",
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.control.fgPlaceholder,
                )
            }
        }
    }
}

/** The text of the issue, pull request or draft. Only that of drafts can be changed here. */
@Composable
private fun Description(item: ProjectItem, items: ItemsController, canEdit: Boolean) {
    var text by remember(item.contentId) { mutableStateOf<ItemText?>(null) }
    var error by remember(item.contentId) { mutableStateOf<String?>(null) }
    var isEditing by rememberSaveable(item.id) { mutableStateOf(false) }
    var draft by rememberSaveable(item.id) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(item.contentId) {
        try {
            text = items.text(item)
        } catch (e: GitHubException) {
            error = e.message
        }
    }
    val current = text
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        when {
            error != null -> Text(error.orEmpty(), color = PrimerTheme.colors.foreground.muted)
            current == null -> Spinner(Modifier.align(Alignment.CenterHorizontally), 24.dp)
            isEditing -> {
                MarkdownEditor(draft, { draft = it }, placeholder = "Add a description", minLines = 5, enabled = !saving)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                    Button("Cancel", { isEditing = false })
                    Button(
                        "Save",
                        {
                            saving = true
                            items.editDraftText(item, draft, { saving = false }) {
                                text = it
                                isEditing = false
                            }
                        },
                        variant = ButtonVariant.Primary,
                        loading = saving,
                    )
                }
            }
            else -> {
                if (current.html.isBlank()) {
                    Text("No description provided.", color = PrimerTheme.colors.foreground.muted, fontStyle = FontStyle.Italic)
                } else {
                    GitHubHtml(current.html, Modifier.fillMaxWidth(), repo = item.repo)
                }
                if (item.kind == ItemKind.Draft && canEdit) {
                    Button(
                        "Edit description",
                        {
                            draft = current.markdown
                            isEditing = true
                        },
                        leadingIcon = Octicons.Pencil16,
                    )
                }
            }
        }
    }
}
