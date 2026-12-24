package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrderField
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.graphql.FindRefsQuery
import kotlin.time.Duration.Companion.milliseconds
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

enum class RefKind(val title: String, val prefix: String) { Branch("Branches", "refs/heads/"), Tag("Tags", "refs/tags/") }

/** Searches the branches and tags of a repository, and creates branches. */
class RefPickerModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val query = MutableStateFlow("")
    val defaultBranch = MutableStateFlow<String?>(null)

    val branches: Pager<String> = pager({ it }) { cursor -> load(RefKind.Branch, cursor) }
    val tags: Pager<String> = pager({ it }) { cursor -> load(RefKind.Tag, cursor) }

    init {
        query.drop(1).debounce(250.milliseconds).distinctUntilChanged().onEach {
            branches.refresh()
            tags.refresh()
        }.launchIn(viewModelScope)
    }

    fun pagerOf(kind: RefKind): Pager<String> = if (kind == RefKind.Branch) branches else tags

    private suspend fun load(kind: RefKind, cursor: String?): Page<String> {
        val order = if (kind == RefKind.Tag) RefOrder(OrderDirection.DESC, RefOrderField.TAG_COMMIT_DATE) else null
        val search = query.value.trim()
        val data = github.query(FindRefsQuery(repo.owner, repo.name, kind.prefix, search, cursor, order)).repository
            ?: throw GitHubException.NotFound()
        defaultBranch.value = data.defaultBranchRef?.name
        val refs = data.refs ?: return Page.empty()
        val names = refs.nodes.orEmpty().mapNotNull { it?.name }
        val default = data.defaultBranchRef?.name
        // GitHub sorts branches by name; the default branch is needed most, so it comes first as on github.com.
        val defaultFirst = kind == RefKind.Branch && cursor == null && default != null && search in default
        val sorted = if (defaultFirst) listOf(default) + (names - default) else names
        return Page(sorted, refs.pageInfo.endCursor.takeIf { refs.pageInfo.hasNextPage }, refs.totalCount)
    }

    /** Creates a branch at the commit [from] points to. */
    fun createBranch(name: String, from: String?, onCreated: (String) -> Unit) = action("create") {
        github.createBranch(Location(repo, from), name)
        showMessage("Created branch $name")
        onCreated(name)
    }
}
