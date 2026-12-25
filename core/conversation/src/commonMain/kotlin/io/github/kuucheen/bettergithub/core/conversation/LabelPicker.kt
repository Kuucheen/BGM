package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.parseHexColor
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Chooses labels of a repository. People with write access can create a new one, which is then selected too. */
@Composable
fun LabelPicker(repo: RepoId, selected: List<LabelUi>, onApply: (List<LabelUi>) -> Unit, onDismiss: () -> Unit) {
    var repositoryId by remember(repo) { mutableStateOf<String?>(null) }
    var newLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val search = rememberRemoteSearch(repo) { query ->
        val repository = query(RepoLabelsQuery(repo.owner, repo.name, query)).repository ?: throw GitHubException.NotFound()
        repositoryId = repository.id.takeIf { repository.viewerPermission.canWrite }
        repository.labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() }
    }
    val creatableIn = repositoryId
    val name = newLabel
    if (name != null && creatableIn != null) {
        CreateLabelDialog(creatableIn, name, onCreate = { onApply(selected + it); onDismiss() }, onDismiss = { newLabel = null })
        return
    }
    val query = search.query.trim()
    val isNew = !search.loading && search.items.none { it.name.equals(query, ignoreCase = true) }
    SearchPanel(
        title = "Apply labels",
        search = search,
        selected = selected,
        key = LabelUi::id,
        onApply = onApply,
        onDismiss = onDismiss,
        placeholder = "Filter labels",
        emptyText = "No labels match",
        footer = if (creatableIn != null && isNew) {
            {
                Divider()
                ActionListItem(
                    text = if (query.isEmpty()) "Create new label" else "Create new label “$query”",
                    icon = Octicons.Plus16,
                    onClick = { newLabel = query },
                )
            }
        } else {
            null
        },
    ) { label ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            IssueLabel(label.name, label.color)
            label.description?.let {
                MutedCaption(it, maxLines = 2)
            }
        }
    }
}

/** The colors github.com suggests for labels. */
private val LABEL_COLORS = listOf(
    "b60205", "d93f0b", "fbca04", "0e8a16", "006b75", "1d76db", "0052cc", "5319e7",
    "e99695", "f9d0c4", "fef2c0", "c2e0c6", "bfdadc", "c5def5", "bfd4f2", "d4c5f9",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateLabelDialog(repositoryId: String, initialName: String, onCreate: (LabelUi) -> Unit, onDismiss: () -> Unit) {
    val github = koinInject<GitHubClient>()
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initialName) }
    var description by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(LABEL_COLORS.random()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val create: () -> Unit = {
        saving = true
        scope.launch {
            try {
                onCreate(MetadataActions(github).createLabel(repositoryId, name.trim(), color, description.trim().ifEmpty { null }))
            } catch (e: GitHubException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
    PrimerDialog(
        title = "New label",
        onDismiss = { if (!saving) onDismiss() },
        buttons = {
            Button("Cancel", onDismiss, enabled = !saving)
            Button(
                "Create label",
                create,
                variant = ButtonVariant.Primary,
                enabled = name.isNotBlank() && parseHexColor(color) != null,
                loading = saving,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            IssueLabel(name.ifBlank { "Label preview" }, color)
            FormField("Name", required = true, error = error) { TextInput(name, { name = it }, placeholder = "Label name") }
            FormField("Description") { TextInput(description, { description = it }, placeholder = "Description (optional)") }
            FormField("Color") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextInput("#$color", { color = it.removePrefix("#").take(6) }, monospace = true, isError = parseHexColor(color) == null)
                    FlowRow { LABEL_COLORS.forEach { ColorSwatch(it, isSelected = it == color, onClick = { color = it }) } }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(hex: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = "Color #$hex" },
        contentAlignment = Alignment.Center,
    ) {
        val border = if (isSelected) colors.border.accentEmphasis else colors.border.muted
        val fill = parseHexColor(hex) ?: colors.background.muted
        Box(Modifier.size(28.dp).clip(CircleShape).background(fill).border(2.dp, border, CircleShape))
    }
}
