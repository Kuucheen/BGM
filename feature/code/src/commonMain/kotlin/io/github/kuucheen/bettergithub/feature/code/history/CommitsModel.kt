package io.github.kuucheen.bettergithub.feature.code.history

import androidx.compose.runtime.Immutable
import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommitAuthor
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitHistoryQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.FindAuthorsQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.UserIdQuery
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** Which commits of a branch are listed. Dates are whole days in the time zone of the device. */
@Immutable
data class CommitFilter(val author: String? = null, val since: LocalDate? = null, val until: LocalDate? = null)

class CommitsModel(
    start: Location,
    author: String?,
    private val github: GitHubClient,
    private val resolver: RefResolver,
) : ScreenModel() {
    private val repo = start.repo
    private val _location = MutableStateFlow(start)
    private val _filter = MutableStateFlow(CommitFilter(author))
    private val _defaultBranch = MutableStateFlow<String?>(null)

    val location: StateFlow<Location> = _location.asStateFlow()
    val filter: StateFlow<CommitFilter> = _filter.asStateFlow()
    val defaultBranch: StateFlow<String?> = _defaultBranch.asStateFlow()

    val commits: Pager<CommitSummary> = pager(CommitSummary::sha) { cursor ->
        resolver.locate(_location.value) { location -> flow { emit(Cached(load(location, cursor), isFresh = true)) } }.first().value
    }

    /** People to filter by. Follows [searchAuthors]. */
    val authors: Pager<UserSummary> = pager(UserSummary::login) {
        val users = github.query(FindAuthorsQuery(repo.owner, repo.name, authorSearch.ifBlank { null })).repository?.mentionableUsers
        Page(
            users?.nodes.orEmpty().mapNotNull { it?.let { user -> UserSummary(user.login, user.name, user.avatarUrl) } },
            nextCursor = null,
        )
    }
    private var authorSearch = ""

    fun searchAuthors(query: String) {
        authorSearch = query
        authors.refresh()
    }

    fun changeFilter(filter: CommitFilter) {
        _filter.value = filter
        commits.refresh(clear = true)
    }

    private suspend fun load(location: Location, cursor: String?): Page<CommitSummary> {
        val filter = _filter.value
        val zone = TimeZone.currentSystemDefault()
        val query = CommitHistoryQuery(
            owner = repo.owner,
            name = repo.name,
            commit = location.commitExpression,
            after = cursor,
            path = location.path.ifEmpty { null },
            author = filter.author?.let { findAuthor(it) },
            since = filter.since?.atStartOfDayIn(zone)?.toString(),
            until = filter.until?.plus(1, DateTimeUnit.DAY)?.atStartOfDayIn(zone)?.toString(),
        )
        val repository = github.query(query).repository ?: throw GitHubException.NotFound()
        _defaultBranch.value = repository.defaultBranchRef?.name
        if (repository.defaultBranchRef == null && location.ref == null) return Page.empty()
        val history = repository.`object`?.onCommit?.history
            ?: throw GitHubException.NotFound("There is no branch, tag or commit named ${location.ref}.")
        _location.value = location
        return Page(
            history.nodes.orEmpty().mapNotNull { it?.commitRow?.toSummary() },
            history.pageInfo.endCursor.takeIf { history.pageInfo.hasNextPage },
        )
    }

    /** GitHub looks for commits by account or by email address. */
    private suspend fun findAuthor(author: String): CommitAuthor {
        if ('@' in author) return CommitAuthor(emails = Optional.present(listOf(author)))
        val id = github.query(UserIdQuery(author)).user?.id ?: throw GitHubException.NotFound("There is no user named $author.")
        return CommitAuthor(id = Optional.present(id))
    }
}
