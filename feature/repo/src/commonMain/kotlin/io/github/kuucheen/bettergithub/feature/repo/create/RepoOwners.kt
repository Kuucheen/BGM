package io.github.kuucheen.bettergithub.feature.repo.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.repo.PickerButton
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoNameCheckQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOwnersQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** An account repositories can be created in. */
data class RepoOwner(val login: String, val avatarUrl: String, val isOrganization: Boolean)

/** The signed-in user first, then the organizations that let them create repositories. */
internal suspend fun GitHubClient.repoOwners(): List<RepoOwner> {
    val viewer = query(RepoOwnersQuery()).viewer
    val organizations = viewer.organizations.nodes.orEmpty().filterNotNull().filter { it.viewerCanCreateRepositories }
    return listOf(RepoOwner(viewer.login, viewer.avatarUrl, false)) + organizations.map { RepoOwner(it.login, it.avatarUrl, true) }
}

enum class NameCheck { None, Checking, Available, Taken }

/** Finds out while the user is typing whether a repository with that name already exists. */
class RepoNameChecker(scope: CoroutineScope, private val github: GitHubClient) {
    private val wanted = MutableStateFlow<RepoId?>(null)
    private val _result = MutableStateFlow(NameCheck.None)
    val result: StateFlow<NameCheck> = _result.asStateFlow()

    init {
        scope.launch {
            wanted.collectLatest { repo ->
                _result.value = if (repo == null) NameCheck.None else NameCheck.Checking
                if (repo == null) return@collectLatest
                delay(350.milliseconds)
                _result.value = lookUp(repo)
            }
        }
    }

    fun check(owner: String?, name: String) {
        wanted.value = if (owner != null && name.isNotEmpty()) RepoId(owner, name) else null
    }

    private suspend fun lookUp(repo: RepoId): NameCheck = try {
        if (github.query(RepoNameCheckQuery(repo.owner, repo.name)).repository != null) NameCheck.Taken else NameCheck.Available
    } catch (_: GitHubException.NotFound) {
        NameCheck.Available
    } catch (_: GitHubException) {
        NameCheck.None
    }
}

/** The name GitHub gives a repository when it contains characters that aren't allowed. */
internal fun repositoryName(typed: String): String = typed.trim().replace(Regex("[^A-Za-z0-9._-]+"), "-")

@Composable
internal fun OwnerPicker(owners: List<RepoOwner>, selected: RepoOwner?, onSelect: (RepoOwner) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val icon = if (selected?.isOrganization == true) Octicons.Organization16 else Octicons.Person16
    PickerButton(selected?.login ?: "Choose an owner", { open = true }, icon = icon)
    if (open) {
        SelectPanel(
            title = "Owner",
            items = owners,
            selected = setOfNotNull(selected),
            onApply = { it.firstOrNull()?.let(onSelect) },
            onDismiss = { open = false },
            searchText = RepoOwner::login,
            multiSelect = false,
            placeholder = "Find an owner",
        ) { owner ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(owner.avatarUrl, null, size = 24.dp, square = owner.isOrganization)
                Text(owner.login)
            }
        }
    }
}
