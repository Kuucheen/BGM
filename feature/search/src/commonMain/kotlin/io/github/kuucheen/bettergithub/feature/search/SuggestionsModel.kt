package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.search.graphql.NumberedSubjectQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SuggestionsQuery
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.results.toResult
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Something with a number that was typed as `owner/name#123`. */
data class NumberedSubject(val repo: RepoId, val number: Int, val title: String, val isPull: Boolean)

@Immutable
data class Suggestions(
    val repositories: List<RepoSummary> = emptyList(),
    val people: List<UserSummary> = emptyList(),
    val subject: NumberedSubject? = null,
    val loading: Boolean = false,
)

private val numberedSubject = Regex("""([\w.-]+)/([\w.-]+)#(\d{1,9})""")

internal fun SearchQuery.numberedReference(): String? {
    val words = text.trim()
    val repo = value("repo")
    val reference = if (repo == null) words else "$repo$words"
    return reference.takeIf { (repo == null || words.startsWith('#')) && numberedSubject.matches(it) }
}

/** A scoped search only needs a lookup when jumping to a specific issue or pull request. */
internal fun suggestionText(query: SearchQuery): String =
    if (query.value("repo") == null) query.text.trim() else query.numberedReference().orEmpty()

/** Finds repositories and people while the user types, starting with the repositories they know. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionsModel(private val github: GitHubClient, private val recents: RecentStore) : ScreenModel() {
    private val text = MutableStateFlow("")

    val suggestions: StateFlow<Suggestions> = text.map { suggestionText(SearchQuery.parse(it)) }
        .distinctUntilChanged().flatMapLatest(::suggest)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Suggestions())

    val recentRepositories = recents.observe(RecentStore.REPOSITORIES)
    val recentSearches: StateFlow<List<SavedSearch>> = searches(RecentStore.SEARCHES)
    val savedSearches: StateFlow<List<SavedSearch>> = searches(SavedSearch.SAVED)

    fun setText(value: String) {
        text.value = value
    }

    fun forgetSearch(search: SavedSearch) = recents.remove(RecentStore.SEARCHES, search.serialize())

    fun forgetSearches() = recents.clear(RecentStore.SEARCHES)

    fun removeSaved(search: SavedSearch) = recents.remove(SavedSearch.SAVED, search.serialize())

    private fun searches(list: String): StateFlow<List<SavedSearch>> {
        val stored = recents.observe(list)
        return stored.map { it.map(SavedSearch::parse) }.stateIn(viewModelScope, SharingStarted.Eagerly, stored.value.map(SavedSearch::parse))
    }

    private fun suggest(text: String): Flow<Suggestions> = flow {
        val known = knownRepositories(text)
        emit(Suggestions(known, loading = text.length >= MIN_LENGTH))
        if (text.length < MIN_LENGTH) return@flow
        delay(TYPING_PAUSE)
        emit(
            try {
                find(text, known)
            } catch (_: GitHubException) {
                Suggestions(known)
            },
        )
    }

    private suspend fun find(text: String, known: List<RepoSummary>): Suggestions {
        numberedSubject.matchEntire(text)?.destructured?.let { (owner, name, number) ->
            return Suggestions(subject = findSubject(RepoId(owner, name), number.toInt()))
        }
        val repo = RepoId.parse(text)
        val name = if (repo != null) "${repo.name} user:${repo.owner} in:name" else "$text in:name"
        val people = "${text.substringBefore('/')} in:login in:name"
        val data = github.query(SuggestionsQuery(repositories = "$name fork:true", own = "$text in:name user:@me fork:true", people = people))
        val own = data.own.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toResult()?.summary }
        val others = data.repositories.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toResult()?.summary }
        val found = own + others
        // Found ones have a description and an avatar, but the known ones keep their place at the top.
        val first = known.map { repository -> found.firstOrNull { it.repo.isSame(repository.repo) } ?: repository }
        return Suggestions(
            repositories = (first + found).distinctBy { "${it.repo}".lowercase() },
            people = data.people.nodes.orEmpty().mapNotNull { it?.personInfo?.toResult()?.user },
        )
    }

    private suspend fun findSubject(repo: RepoId, number: Int): NumberedSubject? {
        val subject = github.query(NumberedSubjectQuery(repo.owner, repo.name, number)).repository?.issueOrPullRequest ?: return null
        val title = subject.onIssue?.title ?: subject.onPullRequest?.title ?: return null
        return NumberedSubject(repo, number, title, isPull = subject.onPullRequest != null)
    }

    private fun knownRepositories(text: String): List<RepoSummary> {
        if (text.isEmpty()) return emptyList()
        val names = recents.observe(RecentStore.FAVORITES).value + recentRepositories.value
        return names.distinctBy { it.lowercase() }.filter { it.contains(text, ignoreCase = true) }.take(MAX_KNOWN)
            .mapNotNull(RepoId::parse).map { RepoSummary(it, description = null) }
    }

    private fun RepoId.isSame(other: RepoId) = "$this".equals("$other", ignoreCase = true)

    private companion object {
        val TYPING_PAUSE = 250.milliseconds
        const val MIN_LENGTH = 2
        const val MAX_KNOWN = 4
    }
}
