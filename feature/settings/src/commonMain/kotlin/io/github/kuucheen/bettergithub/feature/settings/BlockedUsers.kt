package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.settings.graphql.FindUsersQuery
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

@Serializable
private data class BlockedUserResponse(val login: String, val avatarUrl: String, val type: String = "User")

private const val TYPING_PAUSE_MILLIS = 350L

internal class BlockedUsersModel(private val github: GitHubClient) : ScreenModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val blocked: Pager<UserSummary> = pager(UserSummary::login) { cursor ->
        github.getPage<BlockedUserResponse>("/user/blocks", cursor, perPage = 50)
            .map { UserSummary(it.login, null, it.avatarUrl, isOrganization = it.type == "Organization") }
    }

    val found: Pager<UserSummary> = pager(UserSummary::login) {
        // Typing on cancels this, so only the text somebody stops at is searched.
        delay(TYPING_PAUSE_MILLIS)
        Page(github.query(FindUsersQuery(_query.value.trim())).search.nodes.orEmpty().mapNotNull { it?.toSummary() }, null)
    }

    fun search(text: String) {
        _query.value = text
        if (text.isNotBlank()) found.refresh(clear = true)
    }

    fun block(user: UserSummary) {
        blocked.update { listOf(user) + it }
        action(user.login, onError = { blocked.update { it - user } }) { github.put<Unit>("/user/blocks/${user.login}") }
    }

    fun unblock(user: UserSummary) {
        val before = blocked.state.value.items
        blocked.update { list -> list.filter { it.login != user.login } }
        action(user.login, onError = { blocked.update { before } }) { github.delete("/user/blocks/${user.login}") }
    }

    private fun FindUsersQuery.Node.toSummary(): UserSummary? =
        onUser?.let { UserSummary(it.login, it.name, it.avatarUrl, it.bio) }
            ?: onOrganization?.let { UserSummary(it.login, it.name, it.avatarUrl, it.description, isOrganization = true) }
}

@Composable
internal fun BlockedUsersScreen(model: BlockedUsersModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val blocked by model.blocked.state.collectAsStateWithLifecycle()
    val query by model.query.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf<UserSummary?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Blocked users", onBack = navigator::back)
        SearchInput(query, model::search, Modifier.padding(16.dp), placeholder = "Search people to block")
        Divider()
        val searching = query.isNotBlank()
        PagedList(
            pager = if (searching) model.found else model.blocked,
            key = { it.login },
            modifier = Modifier.weight(1f),
            empty = {
                if (searching) {
                    Blankslate("Nobody found", icon = Octicons.Search24)
                } else {
                    Blankslate("You haven't blocked anyone", description = "Search for people above to block them.", icon = Octicons.Blocked24)
                }
            },
        ) { user ->
            val isBlocked = blocked.items.any { it.login == user.login }
            UserRow(user, trailing = {
                Button(
                    if (isBlocked) "Unblock" else "Block",
                    { if (isBlocked) model.unblock(user) else asking = user },
                    variant = if (isBlocked) ButtonVariant.Default else ButtonVariant.Danger,
                    size = ButtonSize.Small,
                )
            })
        }
    }
    asking?.let { user ->
        ConfirmDialog(
            title = "Block ${user.login}?",
            text = "They can no longer comment, open issues or pull requests, star, fork or watch in your repositories, " +
                "and you stop following each other.",
            confirmText = "Block",
            onConfirm = { model.block(user) },
            onDismiss = { asking = null },
            danger = true,
        )
    }
}
