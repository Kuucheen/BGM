package io.github.kuucheen.bettergithub.feature.profile.stars

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.profile.RepoItem
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Creates a list, or changes [list]. It stays open until that worked, so that nothing has to be typed again. */
@Composable
internal fun StarListDialog(
    list: StarList?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, isPrivate: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(list?.name.orEmpty()) }
    var description by remember { mutableStateOf(list?.description.orEmpty()) }
    var isPrivate by remember { mutableStateOf(list?.isPrivate == true) }
    PrimerDialog(
        title = if (list == null) "Create list" else "Edit list",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                if (list == null) "Create" else "Save list",
                { onSave(name.trim(), description.trim(), isPrivate) },
                variant = ButtonVariant.Primary,
                enabled = name.isNotBlank(),
                loading = isSaving,
            )
        },
    ) {
        FormField("List name", required = true) { TextInput(name, { name = it }, placeholder = "⭐️ Name this list") }
        FormField("Description") { TextInput(description, { description = it }, placeholder = "Write a description", minLines = 2) }
        CheckboxRow("Private", isPrivate, { isPrivate = it }, description = "Only you can see this list")
    }
}

/** Puts a starred repository into lists or takes it out of them. */
@Composable
internal fun RepoListsSheet(repo: RepoItem, onDismiss: () -> Unit, onChanged: (list: StarList, contained: Boolean) -> Unit) {
    val model = koinViewModel<RepoListsModel>(key = "lists:${repo.id}") { parametersOf(repo.id) }
    val state by model.lists.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var isCreating by remember { mutableStateOf(false) }
    ShowMessages(model)
    BottomSheet(onDismiss, title = "Lists for ${repo.summary.repo.name}") {
        when (val lists = state) {
            LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) }
            is LoadState.Failed -> ErrorState(lists.error, model.lists::refresh)
            is LoadState.Loaded -> lists.value.forEach { (list, contained) ->
                CheckboxRow(
                    list.name,
                    contained,
                    { model.toggle(list, onChanged) },
                    Modifier.padding(horizontal = 16.dp),
                    description = list.description.ifEmpty { null },
                )
            }
        }
        Divider()
        ActionListItem("Create list", icon = Octicons.Plus16, onClick = { isCreating = true })
    }
    if (isCreating) {
        StarListDialog(null, SAVE_LIST in running, onDismiss = { isCreating = false }) { name, description, isPrivate ->
            model.create(name, description, isPrivate, onChanged) { isCreating = false }
        }
    }
}

/** The lists of [login] next to each other, above their stars. */
@Composable
internal fun StarListCards(login: String, lists: StarLists, onCreate: () -> Unit) {
    val navigator = LocalNavigator.current
    if (lists.lists.isEmpty() && !lists.isOwn) return
    Column(Modifier.padding(bottom = 8.dp)) {
        SectionHeader("Lists", count = lists.lists.size) {
            if (lists.isOwn) Button("Create list", onCreate, size = ButtonSize.Small, leadingIcon = Octicons.Plus16)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max).padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            lists.lists.forEach { list -> StarListCard(list) { navigator.navigate(Route.StarList(login, list.id, list.name)) } }
        }
    }
}

@Composable
private fun StarListCard(list: StarList, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Column(
        Modifier.widthIn(min = 140.dp, max = 220.dp)
            .fillMaxHeight()
            .clip(PrimerShape)
            .border(1.dp, PrimerTheme.colors.border.default, PrimerShape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        Arrangement.spacedBy(2.dp),
    ) {
        Text(list.name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconText(plural(list.count, "repository", "repositories"), Octicons.Lock16.takeIf { list.isPrivate }, color = muted)
    }
}
