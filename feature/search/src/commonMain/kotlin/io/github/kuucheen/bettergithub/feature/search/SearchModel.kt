package io.github.kuucheen.bettergithub.feature.search

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.typeOf
import io.github.kuucheen.bettergithub.feature.search.results.CodeResult
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.SearchResult
import io.github.kuucheen.bettergithub.feature.search.results.SearchSource
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.firstLineOf
import io.github.kuucheen.bettergithub.feature.search.results.replacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The search on screen. [results] belongs to exactly this query and type. */
class ActiveSearch(val query: SearchQuery, val type: SearchType, val results: Pager<SearchResult>) {
    val saved = SavedSearch("$query", type)
}

class SearchModel(query: String, type: SearchType?, github: GitHubClient, private val recents: RecentStore) : StarringModel(github) {
    private val source = SearchSource(github)
    private val _active = MutableStateFlow<ActiveSearch?>(null)

    /** Null until there is something to search for. */
    val active: StateFlow<ActiveSearch?> = _active.asStateFlow()

    // The lists of other types stay, so that going back to a tab doesn't load it again.
    private val pagers = mutableMapOf<SearchType, Pager<SearchResult>>()

    private val _counts = MutableStateFlow<Map<SearchType, Int>>(emptyMap())

    /** Contains only the counts that are known. */
    val counts: StateFlow<Map<SearchType, Int>> = _counts.asStateFlow()
    private var counting: Job? = null

    private val _firstLines = MutableStateFlow<Map<String, List<Int?>>>(emptyMap())

    /** Line numbers of the fragments of each [CodeResult], by its key. */
    val firstLines: StateFlow<Map<String, List<Int?>>> = _firstLines.asStateFlow()
    private val located = mutableSetOf<String>()

    val isSaved: StateFlow<Boolean> = combine(_active, recents.observe(SavedSearch.SAVED)) { search, saved -> search != null && search.saved.serialize() in saved }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        val initial = SearchQuery.parse(query)
        if (!initial.isBlank) search(initial, type)
    }

    /** Without a [type], the query decides, and otherwise what was shown before. */
    fun search(query: SearchQuery, type: SearchType? = null) {
        if (query.isBlank) return
        val previous = _active.value
        val newType = type ?: typeOf(query) ?: previous?.type ?: SearchType.Repositories
        if (query != previous?.query) {
            pagers.clear()
            _counts.value = emptyMap()
            count(query)
        }
        val search = ActiveSearch(query, newType, pagers.getOrPut(newType) { resultsOf(query, newType) })
        _active.value = search
        recents.add(RecentStore.SEARCHES, search.saved.serialize())
    }

    fun show(type: SearchType) {
        _active.value?.let { search(it.query, type) }
    }

    fun toggleSaved() {
        val search = _active.value?.saved?.serialize() ?: return
        val wasSaved = isSaved.value
        if (wasSaved) recents.remove(SavedSearch.SAVED, search) else recents.add(SavedSearch.SAVED, search, MAX_SAVED)
        showMessage(if (wasSaved) "Removed from saved searches" else "Search saved")
    }

    /** Finds out the line numbers of [result], which GitHub doesn't tell. Called once it is on screen. */
    fun locate(result: CodeResult) {
        if (result.fragments.isEmpty() || !located.add(result.key)) return
        viewModelScope.launch {
            try {
                val content = github.getText("repos/${result.repo}/contents/${result.path.encodePath()}", "ref" to result.sha)
                _firstLines.update { lines -> lines + (result.key to result.fragments.map { firstLineOf(content, it.text) }) }
            } catch (_: GitHubException) {
                located -= result.key
            }
        }
    }

    override fun replace(repository: RepositoryResult) {
        pagers[SearchType.Repositories]?.update { it.replacing(repository) }
    }

    private fun resultsOf(query: SearchQuery, type: SearchType): Pager<SearchResult> = pager(SearchResult::key) { cursor ->
        source.page(type, query, cursor).also { page ->
            // The answer to an earlier search can come after the user started another one.
            page.totalCount?.takeIf { _active.value?.query == query }?.let { total -> _counts.update { it + (type to total) } }
        }
    }

    private fun count(query: SearchQuery) {
        counting?.cancel()
        counting = viewModelScope.launch {
            try {
                val counts = source.counts(query)
                _counts.update { counts + it }
            } catch (_: GitHubException) {
                // The tabs work without numbers.
            }
        }
    }

    private companion object {
        const val MAX_SAVED = 100
    }
}
