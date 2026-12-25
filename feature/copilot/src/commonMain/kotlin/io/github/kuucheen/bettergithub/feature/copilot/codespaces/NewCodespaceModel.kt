package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryChoice
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** What GitHub offers for a repository and branch. [error] is set when it doesn't offer codespaces there. */
@Immutable
internal data class CodespaceOptions(
    val devcontainers: List<DevContainer> = emptyList(),
    val machines: List<Machine> = emptyList(),
    val billableOwner: String? = null,
    val error: String? = null,
)

@Serializable
private data class DevContainerList(val devcontainers: List<DevContainer>)

@Serializable
private data class Defaults(val billableOwner: Codespace.Owner? = null)

@Serializable
private data class PermissionCheck(val accepted: Boolean)

internal class NewCodespaceModel(private val github: GitHubClient) : ScreenModel() {
    private val _codespace = MutableStateFlow(NewCodespace())
    val codespace: StateFlow<NewCodespace> = _codespace.asStateFlow()

    private val _defaultBranch = MutableStateFlow<String?>(null)
    val defaultBranch: StateFlow<String?> = _defaultBranch.asStateFlow()

    private val _asksForPermissions = MutableStateFlow(false)

    /** True when the dev container wants access to other repositories, which the user has to decide about. */
    val asksForPermissions: StateFlow<Boolean> = _asksForPermissions.asStateFlow()

    /** Null while loading. */
    val options: StateFlow<CodespaceOptions?> = _codespace.map { it.repo to it.branch }.distinctUntilChanged()
        .transformLatest { (repo, branch) ->
            emit(null)
            if (repo != null) emit(loadOptions(repo, branch))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (NewCodespace) -> NewCodespace) = _codespace.update(change)

    fun selectRepository(choice: RepositoryChoice) {
        _defaultBranch.value = choice.defaultBranch
        change { it.copy(repo = choice.repo, branch = null, devcontainer = null, machine = null) }
    }

    /** Machines and dev containers can differ between branches. */
    fun selectBranch(branch: String) = change { it.copy(branch = branch, devcontainer = null, machine = null) }

    fun create(onCreated: () -> Unit) = action(CREATE) {
        val codespace = _codespace.value
        val repo = codespace.repo ?: return@action
        if (isMissingPermissions(repo, codespace)) _asksForPermissions.value = true else create(repo, codespace.body(), onCreated)
    }

    fun createWithoutPermissions(onCreated: () -> Unit) = action(CREATE) {
        val codespace = _codespace.value
        val repo = codespace.repo ?: return@action
        create(repo, codespace.body(withoutPermissions = true), onCreated)
    }

    fun dismissPermissions() {
        _asksForPermissions.value = false
    }

    private suspend fun create(repo: RepoId, body: JsonObject, onCreated: () -> Unit) {
        github.needing(Requirement.Codespaces) { post<Unit>("/repos/$repo/codespaces", body) }
        _codespace.value = NewCodespace()
        onCreated()
    }

    private suspend fun isMissingPermissions(repo: RepoId, codespace: NewCodespace): Boolean {
        val devcontainer = codespace.devcontainer ?: options.value?.devcontainers?.firstOrNull()?.path ?: return false
        val branch = codespace.branch ?: _defaultBranch.value ?: return false
        return github.needing(Requirement.Codespaces) {
            !get<PermissionCheck>("/repos/$repo/codespaces/permissions_check", "ref" to branch, "devcontainer_path" to devcontainer).accepted
        }
    }

    private suspend fun loadOptions(repo: RepoId, branch: String?): CodespaceOptions = try {
        github.needing(Requirement.Codespaces) {
            coroutineScope {
                val machines = async { get<MachineList>("/repos/$repo/codespaces/machines", "ref" to branch).machines }
                val devcontainers = async { get<DevContainerList>("/repos/$repo/codespaces/devcontainers", "per_page" to 100).devcontainers }
                val defaults = async { get<Defaults>("/repos/$repo/codespaces/new", "ref" to branch) }
                CodespaceOptions(devcontainers.await(), machines.await(), defaults.await().billableOwner?.login)
            }
        }
    } catch (e: GitHubException) {
        CodespaceOptions(error = e.message)
    }

    companion object {
        const val CREATE = "create"
    }
}
