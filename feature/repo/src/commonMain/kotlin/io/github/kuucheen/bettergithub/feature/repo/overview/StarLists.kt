package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.repo.graphql.CreateStarListMutation
import io.github.kuucheen.bettergithub.feature.repo.graphql.StarListItemsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.StarListsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.UpdateStarListsMutation
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** One of the user's lists of starred repositories. */
data class StarList(val id: String, val name: String, val description: String?, val isPrivate: Boolean, val containsRepo: Boolean)

class StarListsModel(private val repositoryId: String, private val github: GitHubClient) : ScreenModel() {
    val lists: Loader<List<StarList>> = freshLoader {
        github.query(StarListsQuery()).viewer.lists.nodes.orEmpty().filterNotNull().map { list ->
            val page = list.items
            val contains = page.nodes.orEmpty().any { it?.onRepository?.id == repositoryId } ||
                (page.pageInfo.hasNextPage && isOnLaterPage(list.id, page.pageInfo.endCursor))
            StarList(list.id, list.name, list.description, list.isPrivate, contains)
        }
    }

    /** GitHub doesn't tell which lists a repository is in, so long lists have to be searched to the end. */
    private suspend fun isOnLaterPage(listId: String, firstCursor: String?): Boolean {
        var cursor = firstCursor
        while (cursor != null) {
            val page = github.query(StarListItemsQuery(listId, cursor)).node?.onUserList?.items ?: return false
            if (page.nodes.orEmpty().any { it?.onRepository?.id == repositoryId }) return true
            cursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }
        }
        return false
    }

    fun toggle(list: StarList, onStarred: () -> Unit) {
        if (UPDATE in running.value) return
        setContained(list.id, !list.containsRepo)
        action(UPDATE, onError = { setContained(list.id, list.containsRepo) }) {
            save()
            if (!list.containsRepo) onStarred()
        }
    }

    /** Creates a list and puts the repository into it. */
    fun create(name: String, description: String, isPrivate: Boolean, onStarred: () -> Unit) {
        action(UPDATE) {
            val created = github.mutate(
                CreateStarListMutation(name.trim(), description.trim().ifEmpty { null }, isPrivate),
            ).createUserList?.list
                ?: return@action
            lists.update { it + StarList(created.id, created.name, created.description, created.isPrivate, containsRepo = true) }
            save()
            onStarred()
        }
    }

    private suspend fun save() {
        val ids = lists.state.value.valueOrNull.orEmpty().filter { it.containsRepo }.map { it.id }
        github.mutate(UpdateStarListsMutation(repositoryId, ids))
    }

    private fun setContained(listId: String, contained: Boolean) =
        lists.update { all -> all.map { if (it.id == listId) it.copy(containsRepo = contained) else it } }

    companion object {
        const val UPDATE = "update"
    }
}

/** Puts a repository into lists. Doing so also stars it. */
@Composable
internal fun StarListsSheet(repositoryId: String, starred: Boolean, repoModel: RepoModel, onDismiss: () -> Unit) {
    val model = koinViewModel<StarListsModel>(key = "lists:$repositoryId") { parametersOf(repositoryId) }
    val state by model.lists.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val onStarred = { repoModel.setStarred(true) }
    ShowMessages(model)
    BottomSheet(onDismiss, title = "Add to list") {
        when (val lists = state) {
            LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) }
            is LoadState.Failed -> ErrorState(lists.error, model.lists::refresh)
            is LoadState.Loaded -> lists.value.forEach { list -> StarListRow(list) { model.toggle(list, onStarred) } }
        }
        Divider()
        ActionListItem("Create list", icon = Octicons.Plus16, onClick = { creating = true })
        if (starred) {
            ActionListItem("Unstar", icon = Octicons.StarFill16, iconTint = PrimerTheme.colors.button.star, onClick = {
                repoModel.toggleStar()
                onDismiss()
            })
        }
    }
    if (creating) {
        CreateListDialog(
            onDismiss = { creating = false },
        ) { name, description, isPrivate -> model.create(name, description, isPrivate, onStarred) }
    }
}

@Composable
private fun StarListRow(list: StarList, onToggle: () -> Unit) {
    ActionListItem(
        onClick = onToggle,
        leading = { Checkbox(list.containsRepo, null) },
        trailing = if (list.isPrivate) ({ Label("Private", variant = LabelVariant.Muted) }) else null,
    ) {
        Text(list.name)
        if (!list.description.isNullOrBlank()) {
            Text(list.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

@Composable
private fun CreateListDialog(onDismiss: () -> Unit, onCreate: (name: String, description: String, isPrivate: Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    PrimerDialog(
        title = "Create list",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Create",
                {
                    onCreate(name, description, isPrivate)
                    onDismiss()
                },
                variant = ButtonVariant.Primary,
                enabled = name.isNotBlank(),
            )
        },
    ) {
        FormField("List name", required = true) { TextInput(name, { name = it }, placeholder = "⭐️ Name this list") }
        FormField("Description") { TextInput(description, { description = it }, placeholder = "Write a description", minLines = 2) }
        CheckboxRow("Private", isPrivate, { isPrivate = it }, description = "Only you can see this list")
    }
}
