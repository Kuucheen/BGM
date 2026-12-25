package io.github.kuucheen.bettergithub.feature.code.branches

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.graphql.BranchDetailsQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.BranchesQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.DeleteBranchAtMutation
import io.github.kuucheen.bettergithub.feature.code.shared.BatchLoader
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.createBranch
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** GitHub can't sort branches by date, so the app needs to know all of them. This many pages are loaded without asking. */
private const val PAGES_AT_ONCE = 8

class BranchesModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val search = MutableStateFlow("")

    val list: Loader<BranchList> = loader {
        flow {
            var known: BranchList? = null
            repeat(PAGES_AT_ONCE) {
                val before = known
                if (before != null && before.next == null) return@flow
                val list = before.plus(load(before?.next))
                known = list
                emit(Cached(list, isFresh = true))
            }
        }
    }

    val details = BatchLoader(viewModelScope, batchSize = 10, ::loadDetails)

    init {
        search.debounce(300.milliseconds)
            .distinctUntilChanged()
            .onEach { if (it.isNotBlank()) searchOnline(it.trim()) }
            .launchIn(viewModelScope)
    }

    fun refresh() {
        details.clear()
        list.refresh()
    }

    fun loadMore() = action("more") {
        val known = list.state.value.valueOrNull ?: return@action
        val page = load(known.next)
        list.update { it.plus(page) }
    }

    /** Finds branches that aren't loaded yet. */
    private fun searchOnline(query: String) {
        if (list.state.value.valueOrNull?.next == null) return
        action("search") {
            val found = github.query(BranchesQuery(repo.owner, repo.name, query, null)).toBranchList()
            list.update { known -> known.copy(branches = (known.branches + found.branches).distinctBy { it.id }) }
        }
    }

    private suspend fun load(cursor: String?): BranchList = github.query(BranchesQuery(repo.owner, repo.name, null, cursor)).toBranchList()

    private fun BranchList?.plus(page: BranchList) =
        if (this == null) page else page.copy(branches = (branches + page.branches).distinctBy { it.id })

    private suspend fun loadDetails(ids: List<String>): Map<String, BranchDetails> {
        val base = list.state.value.valueOrNull?.defaultBranch ?: return emptyMap()
        return github.query(BranchDetailsQuery(ids, base)).nodes.mapNotNull { node -> node?.onRef?.let { it.id to it.toDetails() } }.toMap()
    }

    fun create(name: String, start: String?, onCreated: () -> Unit) = action("create") {
        github.createBranch(Location(repo, start), name)
        showMessage("Created branch $name")
        onCreated()
        list.reload()
    }

    fun delete(branch: Branch) {
        change(branch) { it.copy(isDeleted = true) }
        action("change:${branch.id}", onError = { change(branch) { it.copy(isDeleted = false) } }) {
            val repositoryId = list.state.value.valueOrNull?.repositoryId ?: return@action
            // Deleted only as it is on screen, so that commits somebody pushed since then aren't lost.
            github.mutate(DeleteBranchAtMutation(repositoryId, "refs/heads/${branch.name}", branch.sha))
        }
    }

    fun restore(branch: Branch) = action("change:${branch.id}") {
        val repositoryId = list.state.value.valueOrNull?.repositoryId ?: return@action
        val id = github.createBranch(repositoryId, branch.name, branch.sha)
        change(branch) { it.copy(id = id, isDeleted = false) }
    }

    fun rename(branch: Branch, name: String) {
        if (list.state.value.valueOrNull?.branches.orEmpty().any { it.name == name && !it.isDeleted }) {
            return showMessage("There already is a branch named $name")
        }
        change(branch) { it.copy(name = name) }
        action("change:${branch.id}", onError = { change(branch) { it.copy(name = branch.name) } }) {
            github.post<Unit>("repos/$repo/branches/${branch.name.encodeSegment()}/rename", buildJsonObject { put("new_name", name) })
            list.reload()
        }
    }

    fun makeDefault(branch: Branch) {
        val before = list.state.value.valueOrNull?.defaultBranch
        list.update { it.copy(defaultBranch = branch.name) }
        action("default", onError = { list.update { it.copy(defaultBranch = before) } }) {
            github.patch<Unit>("repos/$repo", buildJsonObject { put("default_branch", branch.name) })
            showMessage("${branch.name} is now the default branch")
            details.clear()
        }
    }

    private fun change(branch: Branch, change: (Branch) -> Branch) =
        list.update { list -> list.copy(branches = list.branches.map { if (it.id == branch.id) change(it) else it }) }
}
