package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.PersonResponse
import io.github.kuucheen.bettergithub.feature.profile.peopleOf
import io.github.kuucheen.bettergithub.feature.profile.repos.TYPING_DELAY
import io.github.kuucheen.bettergithub.feature.profile.searchPeople
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

class BlockedUsersModel(org: String, private val github: GitHubClient) : ScreenModel() {
    private val path = "/orgs/$org/blocks"

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val blocked: Pager<PersonItem> = pager(PersonItem::id) { cursor ->
        val page = github.getPage<PersonResponse>(path, cursor)
        Page(github.peopleOf(page.items), page.nextCursor)
    }

    /** People to block. */
    val found: Pager<PersonItem> = pager(PersonItem::id) {
        // Typing on cancels this, so GitHub is only asked when somebody pauses.
        delay(TYPING_DELAY)
        Page(github.searchPeople(query.value.trim()), null)
    }

    fun search(text: String) {
        _query.value = text
        if (text.isNotBlank()) found.refresh(clear = true)
    }

    fun setBlocked(person: PersonItem, isBlocked: Boolean) {
        if (person.id in running.value) return
        val show = { isShown: Boolean -> blocked.update { if (isShown) listOf(person) + it else it - person } }
        show(isBlocked)
        action(person.id, onError = { show(!isBlocked) }) {
            if (isBlocked) github.put<Unit>("$path/${person.login}") else github.delete("$path/${person.login}")
        }
    }
}

@Composable
internal fun BlockedUsersSettings(org: String, model: BlockedUsersModel = koinViewModel { parametersOf(org) }) {
    val query by model.query.collectAsStateWithLifecycle()
    val blocked by model.blocked.state.collectAsStateWithLifecycle()
    var asked by remember { mutableStateOf<PersonItem?>(null) }
    val isSearching = query.isNotBlank()
    OrgSettingsPage(org, OrgSettingsSection.BlockedUsers, model) {
        SearchInput(query, model::search, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), placeholder = "Search people to block")
        Divider()
        PagedList(
            pager = if (isSearching) model.found else model.blocked,
            key = { it.id },
            empty = {
                if (isSearching) {
                    Blankslate("Nobody found", icon = Octicons.Search24)
                } else {
                    val description = "Blocked users can't contribute to the repositories of $org."
                    Blankslate("Nobody is blocked", description = description, icon = Octicons.Blocked24)
                }
            },
        ) { person ->
            val isBlocked = blocked.items.any { it.id == person.id }
            UserRow(
                person.summary,
                trailing = {
                    if (isBlocked) {
                        Button("Unblock", { model.setBlocked(person, false) }, size = ButtonSize.Small)
                    } else {
                        Button("Block", { asked = person }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
                    }
                },
            )
        }
    }
    asked?.let { person ->
        ConfirmDialog(
            title = "Block ${person.login}?",
            text = "They can no longer open issues or pull requests, comment, or fork repositories of $org, and are removed from its collaborators.",
            confirmText = "Block",
            onConfirm = { model.setBlocked(person, true) },
            onDismiss = { asked = null },
            danger = true,
        )
    }
}
