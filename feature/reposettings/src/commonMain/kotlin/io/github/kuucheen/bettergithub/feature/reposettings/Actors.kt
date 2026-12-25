package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.AnyoneSearchQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.MemberSearchQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.fragment.AppActor
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.fragment.PersonActor
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.fragment.TeamActor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

enum class ActorKind(val title: String) { Person("User"), Team("Team"), App("App") }

/** Somebody who can be given access or an exception from a rule. [handle] is the login or slug. */
data class Actor(val kind: ActorKind, val nodeId: String, val databaseId: Long?, val handle: String, val name: String, val avatarUrl: String?)

internal fun PersonActor.toActor() = Actor(ActorKind.Person, id, databaseId?.toLong(), login, fullName?.ifBlank { null } ?: login, avatarUrl)

internal fun TeamActor.toActor() = Actor(ActorKind.Team, id, databaseId?.toLong(), slug, name, teamAvatarUrl)

internal fun AppActor.toActor() = Actor(ActorKind.App, id, databaseId?.toLong(), slug, name, logoUrl)

/** Whom an [ActorPicker] offers. */
enum class ActorScope { Anyone, RepositoryMembers }

/** Finds people, and teams if the repository belongs to an organization. */
class ActorSearchModel(private val repo: RepoId, private val scope: ActorScope, private val github: GitHubClient) : ScreenModel() {
    private val query = MutableStateFlow("")

    /** Null while searching for the first time. */
    val results: StateFlow<List<Actor>?> = query
        .mapLatest {
            if (it.isNotEmpty()) delay(300)
            find(it)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun search(text: String) {
        query.value = text.trim()
    }

    private suspend fun find(text: String): List<Actor> = try {
        when (scope) {
            ActorScope.Anyone -> if (text.isEmpty()) emptyList() else findAnyone(text)
            ActorScope.RepositoryMembers -> findMembers(text)
        }
    } catch (e: GitHubException) {
        showMessage(e.message)
        emptyList()
    }

    private suspend fun findAnyone(text: String): List<Actor> {
        val data = github.query(AnyoneSearchQuery(text, repo.owner))
        return data.organization?.teams?.nodes.orEmpty().mapNotNull { it?.teamActor?.toActor() } +
            data.search.nodes.orEmpty().mapNotNull { it?.personActor?.toActor() }
    }

    private suspend fun findMembers(text: String): List<Actor> {
        val data = github.query(MemberSearchQuery(repo.owner, repo.name, text.ifEmpty { null }))
        return data.organization?.teams?.nodes.orEmpty().mapNotNull { it?.teamActor?.toActor() } +
            data.repository?.assignableUsers?.nodes.orEmpty().mapNotNull { it?.personActor?.toActor() }
    }
}

/** Searches for one person or team to add to a list. Those in [exclude] are already on it. */
@Composable
internal fun ActorPicker(
    repo: RepoId,
    title: String,
    scope: ActorScope,
    exclude: List<Actor>,
    onPick: (Actor) -> Unit,
    onDismiss: () -> Unit,
    model: ActorSearchModel = koinViewModel(key = "actors:$scope") { parametersOf(repo, scope) },
) {
    val results by model.results.collectAsStateWithLifecycle()
    // The two APIs of GitHub can have different ids for the same person.
    val excluded = exclude.map { it.kind to it.handle }.toSet()
    SelectPanel(
        title = title,
        items = results.orEmpty().filter { (it.kind to it.handle) !in excluded },
        selected = emptySet(),
        onApply = { onPick(it.first()) },
        onDismiss = {
            model.search("")
            onDismiss()
        },
        searchText = { it.handle },
        multiSelect = false,
        loading = results == null,
        placeholder = "Search by username, name or team",
        emptyText = if (scope == ActorScope.Anyone) "Type a name to find people and teams" else "Nobody found",
        onSearch = model::search,
    ) { ActorSummary(it) }
}

@Composable
internal fun ActorSummary(actor: Actor, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Avatar(actor.avatarUrl, null, size = 32.dp, square = actor.kind != ActorKind.Person)
        Column {
            Text(actor.name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = if (actor.kind == ActorKind.Person) actor.handle else "${actor.kind.title} · ${actor.handle}"
            if (details != actor.name) MutedText(details)
        }
    }
}

/** The rows of a list of people, teams and apps, ending with a button to add another one. */
internal fun CardScope.actors(actors: List<Actor>, addText: String, onAdd: () -> Unit, onRemove: (Actor) -> Unit, canAdd: Boolean = true) {
    actors.forEach { actor ->
        row {
            ActionListItem(trailing = { IconButton(Octicons.X16, "Remove ${actor.name}", { onRemove(actor) }, iconSize = 16.dp) }) {
                ActorSummary(actor)
            }
        }
    }
    if (canAdd) row { ActionListItem(addText, icon = Octicons.Plus16, onClick = onAdd) }
}
