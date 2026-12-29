package io.github.kuucheen.bettergithub.feature.search.results

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchCountsQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchDiscussionsQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchIssuesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchUsersQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.NextPage
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.textFor
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

@Serializable
internal data class RestPage<T>(val totalCount: Int, val items: List<T>)

@Serializable
private data class OwnerResponse(val login: String, val avatarUrl: String)

@Serializable
private data class RepositoryResponse(val name: String, val owner: OwnerResponse)

@Serializable
private data class MatchResponse(val property: String? = null, val fragment: String, val matches: List<MatchPosition> = emptyList())

@Serializable
private data class MatchPosition(val indices: List<Int>)

@Serializable
private data class CodeResponse(val path: String, val url: String, val repository: RepositoryResponse, val textMatches: List<MatchResponse> = emptyList())

@Serializable
private data class CommitAuthorResponse(val name: String, val date: Instant)

@Serializable
private data class CommitDetailsResponse(val message: String, val author: CommitAuthorResponse)

@Serializable
private data class CommitResponse(val sha: String, val commit: CommitDetailsResponse, val author: OwnerResponse? = null, val repository: RepositoryResponse)

@Serializable
internal data class TopicResponse(
    val name: String,
    val displayName: String? = null,
    val shortDescription: String? = null,
    val featured: Boolean = false,
    val curated: Boolean = false,
) {
    fun toResult() = TopicResult(name, displayName ?: name, shortDescription, featured, curated)
}

/** Loads search results: from GraphQL where possible, because REST only allows a few searches a minute. */
class SearchSource(private val github: GitHubClient) {
    suspend fun page(type: SearchType, query: SearchQuery, cursor: String?): Page<SearchResult> {
        val text = query.textFor(type)
        return when (type) {
            SearchType.Repositories -> repositories(text, cursor).map { it }
            SearchType.Issues, SearchType.PullRequests -> conversations(text, cursor)
            SearchType.Discussions -> discussions(text, cursor)
            SearchType.Users, SearchType.Organizations -> people(text, cursor)
            SearchType.Code -> rest<CodeResponse>("code", query, cursor).map { it.toResult() }
            SearchType.Commits -> rest<CommitResponse>("commits", query, cursor).map { it.toResult() }
            SearchType.Topics -> rest<TopicResponse>("topics", query, cursor).map { it.toResult() }
        }
    }

    /** How many results there are of the types that can be counted at once. */
    suspend fun counts(query: SearchQuery): Map<SearchType, Int> {
        fun text(type: SearchType) = query.textFor(type)
        val data = github.query(
            SearchCountsQuery(
                text(SearchType.Repositories), text(SearchType.Issues), text(SearchType.PullRequests), text(SearchType.Users), text(SearchType.Organizations),
            ),
        )
        return mapOf(
            SearchType.Repositories to data.repositories.repositoryCount,
            SearchType.Issues to data.issues.issueCount,
            SearchType.PullRequests to data.pulls.issueCount,
            SearchType.Discussions to data.discussions.discussionCount,
            SearchType.Users to data.users.userCount,
            SearchType.Organizations to data.organizations.userCount,
        )
    }

    suspend fun repositories(text: String, cursor: String?): Page<RepositoryResult> {
        val search = github.query(SearchRepositoriesQuery(text, PAGE_SIZE, cursor)).search
        return Page(search.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toResult() }, search.pageInfo.nextPage.cursor, search.repositoryCount)
    }

    private suspend fun conversations(text: String, cursor: String?): Page<SearchResult> {
        val search = withMatches { github.query(SearchIssuesQuery(text, PAGE_SIZE, cursor, matches = it)) }.search
        val items = search.edges.orEmpty().mapNotNull { edge ->
            val matches = edge?.textMatches.orEmpty().mapNotNull { it?.match }
            edge?.node?.issueInfo?.toResult(matches) ?: edge?.node?.pullInfo?.toResult(matches)
        }
        return Page(items, search.pageInfo.nextPage.cursor, search.issueCount)
    }

    private suspend fun discussions(text: String, cursor: String?): Page<SearchResult> {
        val search = withMatches { github.query(SearchDiscussionsQuery(text, cursor, matches = it)) }.search
        val items = search.edges.orEmpty().mapNotNull { edge -> edge?.node?.onDiscussion?.toResult(edge.textMatches.orEmpty().mapNotNull { it?.match }) }
        return Page(items, search.pageInfo.nextPage.cursor, search.discussionCount)
    }

    /** For some searches GitHub fails to find out what matched, and then sends an error instead of the results. */
    private suspend fun <T> withMatches(search: suspend (matches: Boolean) -> T): T = try {
        search(true)
    } catch (_: GitHubException.Validation) {
        search(false)
    } catch (error: GitHubException.Server) {
        // GitHub also reports failures computing text matches as internal GraphQL errors.
        if (error.status != null) throw error
        search(false)
    }

    private suspend fun people(text: String, cursor: String?): Page<SearchResult> {
        val search = github.query(SearchUsersQuery(text, cursor)).search
        return Page(search.nodes.orEmpty().mapNotNull { it?.personInfo?.toResult() }, search.pageInfo.nextPage.cursor, search.userCount)
    }

    /** Read as text because highlighted matches need their own media type. The order is a parameter here and not part of the query. */
    private suspend inline fun <reified T> rest(kind: String, query: SearchQuery, cursor: String?): Page<T> {
        val page = cursor?.toInt() ?: 1
        val sort = query.value("sort")
        val body = github.getText(
            "search/$kind",
            "q" to "${query.without("sort")}",
            "sort" to sort?.removeSuffix("-asc")?.removeSuffix("-desc"),
            "order" to sort?.let { if (it.endsWith("-asc")) "asc" else "desc" },
            "per_page" to PAGE_SIZE,
            "page" to page,
            accept = "application/vnd.github.text-match+json",
        )
        val result = try {
            GitHubClient.json.decodeFromString<RestPage<T>>(body)
        } catch (e: SerializationException) {
            throw GitHubException.Unexpected("GitHub sent a response the app doesn't understand.", e)
        }
        val hasMore = result.items.isNotEmpty() && page * PAGE_SIZE < minOf(result.totalCount, MAX_RESULTS)
        return Page(result.items, if (hasMore) "${page + 1}" else null, result.totalCount)
    }

    private val NextPage.cursor: String? get() = endCursor.takeIf { hasNextPage }

    private companion object {
        const val PAGE_SIZE = 30

        /** GitHub never returns more than this for one search. */
        const val MAX_RESULTS = 1000
    }
}

private val RepositoryResponse.id get() = RepoId(owner.login, name)

private fun CodeResponse.toResult() = CodeResult(
    repo = repository.id,
    ownerAvatarUrl = repository.owner.avatarUrl,
    path = path,
    sha = url.substringAfter("ref=", "").ifEmpty { null },
    fragments = textMatches.filter { it.property == "content" }.map { match ->
        HighlightedText(match.fragment, match.matches.filter { it.indices.size == 2 }.map { it.indices[0] until it.indices[1] })
    },
)

private fun CommitResponse.toResult() = CommitResult(
    repo = repository.id,
    sha = sha,
    title = commit.message.lineSequence().first(),
    author = author?.login ?: commit.author.name,
    avatarUrl = author?.avatarUrl,
    date = commit.author.date,
)
