package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.search.graphql.RecommendedRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.StarredRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.id
import io.github.kuucheen.bettergithub.feature.search.results.toResult
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** The newest release of a repository the user starred. */
@Immutable
data class StarredRelease(val repo: RepoId, val ownerAvatarUrl: String, val name: String, val tag: String, val publishedAt: Instant)

/** What the app knows about a repository the user starred, which tells what else they may like. */
data class StarredRepository(val repo: RepoId, val topics: List<String>, val release: StarredRelease?)

/** Topics that say nothing about what a repository is for. */
private val vagueTopics = setOf(
    "hacktoberfest", "awesome", "awesome-list", "list", "lists", "resources", "library", "framework", "tool", "tools", "app",
)

private val RELEASE_AGE = 30.days
private const val MAX_RELEASES = 5

/** GitHub refuses searches in many repositories at once. */
private const val MAX_SEARCHED_REPOSITORIES = 12

fun StarredRepositoriesQuery.Data.toStarred(): List<StarredRepository> = viewer.starredRepositories.nodes.orEmpty().filterNotNull().map { node ->
    val repo = node.repositoryName.id
    StarredRepository(
        repo = repo,
        topics = node.repositoryTopics.nodes.orEmpty().mapNotNull { it?.topic?.name },
        release = node.latestRelease?.let { release ->
            val name = release.name?.ifBlank { null } ?: release.tagName
            release.publishedAt?.let { StarredRelease(repo, node.owner.avatarUrl, name, release.tagName, it) }
        },
    )
}

/** The [count] topics that most of the starred repositories have in common. One repository alone doesn't make a preference. */
fun List<StarredRepository>.favoriteTopics(count: Int = 3): List<String> = flatMap { it.topics.distinct() }
    .filter { it !in vagueTopics }
    .groupingBy { it }.eachCount()
    .filterValues { it > 1 }.entries
    .sortedByDescending { it.value }
    .take(count).map { it.key }

fun List<StarredRepository>.recentReleases(now: Instant): List<StarredRelease> =
    mapNotNull { it.release }.filter { now - it.publishedAt < RELEASE_AGE }.sortedByDescending { it.publishedAt }.take(MAX_RELEASES)

fun recommendationSearch(topic: String, today: LocalDate): String =
    "topic:$topic stars:>50 pushed:>=${today.minus(DatePeriod(months = 1))} archived:false sort:stars-desc"

/** Open issues that ask for help in the first of these repositories, or null if there are none. */
fun List<StarredRepository>.helpWantedSearch(): String? {
    if (isEmpty()) return null
    val repositories = take(MAX_SEARCHED_REPOSITORIES).joinToString(" OR ") { "repo:${it.repo}" }
    return "is:issue is:open no:assignee (label:\"good first issue\" OR label:\"help wanted\") ($repositories) sort:created-desc"
}

/** Repositories of all topics by turns, without those the user starred already. */
fun RecommendedRepositoriesQuery.Data.toRecommendations(count: Int): List<RepositoryResult> = byTurns(
    listOf(
        first.nodes.orEmpty().mapNotNull { it?.repositoryInfo },
        second.nodes.orEmpty().mapNotNull { it?.repositoryInfo },
        third.nodes.orEmpty().mapNotNull { it?.repositoryInfo },
    ),
).filter { !it.viewerHasStarred }.map { it.toResult() }.distinctBy { it.id }.take(count)

internal fun <T> byTurns(lists: List<List<T>>): List<T> =
    (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
