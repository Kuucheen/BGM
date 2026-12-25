package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.graphql.MyOrganizationsQuery
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryChoice
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import io.github.kuucheen.bettergithub.feature.copilot.shared.poll
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** Whose codespaces are listed: the user's own, or those of all members of [organization]. */
internal data class CodespaceFilter(val organization: String? = null, val repository: RepositoryChoice? = null)

@Serializable
internal data class MachineList(val machines: List<Machine>)

internal class CodespacesModel(private val github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(CodespaceFilter())
    val filter: StateFlow<CodespaceFilter> = _filter.asStateFlow()

    val codespaces: Pager<Codespace> = pager(Codespace::name, ::load)

    val secrets: Pager<CodespaceSecret> = pager(CodespaceSecret::name) { cursor ->
        github.needing(Requirement.CodespaceSecrets) { getPage("/user/codespaces/secrets", cursor, itemsKey = "secrets") }
    }

    /** Logins of the organizations whose codespaces the user may see. */
    val organizations: Loader<List<String>> = loader {
        github.cachedQuery(MyOrganizationsQuery()).map { result ->
            val nodes = result.value.viewer.organizations.nodes.orEmpty()
            Cached(nodes.mapNotNull { node -> node?.takeIf { it.viewerCanAdminister }?.login }, result.isFresh)
        }
    }

    fun setFilter(filter: CodespaceFilter) {
        _filter.value = filter
        codespaces.refresh(clear = true)
    }

    suspend fun poll(): Boolean {
        val filter = _filter.value
        // While something is being changed, an answer may still describe the time before that.
        val wanted = { _filter.value == filter && running.value.all { it.startsWith(EXPORT) } }
        return codespaces.poll(Codespace::name, wanted) { load(null) }
    }

    fun start(codespace: Codespace) = changeState(codespace, CodespaceState.Starting) {
        post<Codespace>("${codespace.path}/start")
    }

    fun stop(codespace: Codespace) = changeState(codespace, CodespaceState.ShuttingDown) {
        post<Codespace>("${codespace.path}/stop")
    }

    fun delete(codespace: Codespace) {
        val before = codespaces.state.value.items
        codespaces.update { list -> list.filter { it.name != codespace.name } }
        action("delete:${codespace.name}", onError = { codespaces.update { before } }) { needingAccess { delete(codespace.path) } }
    }

    fun rename(codespace: Codespace, name: String) = edit(codespace, codespace.copy(displayName = name), "display_name" to name)

    /** A new machine is used from the next start on. */
    fun changeMachine(codespace: Codespace, machine: Machine) {
        edit(codespace, codespace.copy(machine = machine), "machine" to machine.name)
        if (codespace.state == CodespaceState.Available) showMessage("The new machine is used after the next restart.")
    }

    suspend fun machines(codespace: Codespace): List<Machine> = needingAccess { get<MachineList>("${codespace.path}/machines").machines }

    /** Pushes the changes to a branch, or to a fork when the user can't push to the repository. */
    fun export(codespace: Codespace, onDone: (branch: String) -> Unit) = action(exportKey(codespace)) {
        val path = "${codespace.path}/exports"
        var export = needingAccess { post<CodespaceExport>(path) }
        var attempts = 0
        while (export.isRunning && attempts++ < MAX_EXPORT_CHECKS) {
            delay(3.seconds)
            export = needingAccess { get("$path/${export.id ?: "latest"}") }
        }
        val branch = export.branch
        when {
            export.succeeded && branch != null -> onDone(branch)
            export.isRunning -> showMessage("The export takes longer than usual. Look for the new branch later.")
            else -> showMessage("GitHub couldn't export the changes of ${codespace.title}.")
        }
    }

    fun deleteSecret(secret: CodespaceSecret) {
        val before = secrets.state.value.items
        secrets.update { list -> list - secret }
        action("secret:${secret.name}", onError = { secrets.update { before } }) {
            github.needing(Requirement.CodespaceSecrets) { delete("/user/codespaces/secrets/${secret.name}") }
        }
    }

    private fun changeState(codespace: Codespace, meanwhile: CodespaceState, change: suspend GitHubClient.() -> Codespace) {
        replace(codespace.copy(state = meanwhile))
        action("state:${codespace.name}", onError = { replace(codespace) }) { replace(needingAccess(change)) }
    }

    private fun edit(codespace: Codespace, changed: Codespace, vararg fields: Pair<String, Any?>) {
        replace(changed)
        action("edit:${codespace.name}", onError = { replace(codespace) }) {
            replace(needingAccess { patch<Codespace>(codespace.path, jsonBody(*fields)) })
        }
    }

    private fun replace(codespace: Codespace) = codespaces.update { list -> list.map { if (it.name == codespace.name) codespace else it } }

    private suspend fun load(cursor: String?): Page<Codespace> = needingAccess {
        val filter = _filter.value
        val repositoryId = filter.repository?.databaseId
        if (filter.organization == null) {
            getPage("/user/codespaces", cursor, "repository_id" to repositoryId, itemsKey = "codespaces")
        } else {
            getPage("/orgs/${filter.organization}/codespaces", cursor, itemsKey = "codespaces")
        }
    }

    private suspend fun <T> needingAccess(block: suspend GitHubClient.() -> T): T =
        github.needing(if (_filter.value.organization == null) Requirement.Codespaces else Requirement.OrganizationCodespaces, block)

    private val Codespace.path: String
        get() {
            val organization = _filter.value.organization ?: return "/user/codespaces/${name.encodeSegment()}"
            return "/orgs/$organization/members/${owner.login}/codespaces/${name.encodeSegment()}"
        }

    companion object {
        private const val MAX_EXPORT_CHECKS = 60

        private const val EXPORT = "export:"

        fun exportKey(codespace: Codespace) = "$EXPORT${codespace.name}"
    }
}
