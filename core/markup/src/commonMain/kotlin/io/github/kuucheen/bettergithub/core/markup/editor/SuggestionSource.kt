package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.markup.graphql.SuggestIssuesQuery
import io.github.kuucheen.bettergithub.core.markup.graphql.SuggestPeopleQuery
import io.github.kuucheen.bettergithub.core.markup.graphql.fragment.SuggestedIssue
import io.github.kuucheen.bettergithub.core.markup.graphql.fragment.SuggestedPerson
import io.github.kuucheen.bettergithub.core.markup.graphql.fragment.SuggestedPullRequest
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import kotlinx.coroutines.flow.first

/** Something that can be inserted. [insert] replaces the trigger and what was typed after it. */
@Immutable
internal sealed interface Suggestion {
    val insert: String

    data class Person(val login: String, val name: String?, val avatarUrl: String?) : Suggestion {
        override val insert get() = "@$login"
    }

    data class Issue(val number: Int, val title: String, val state: SubjectState) : Suggestion {
        override val insert get() = "#$number"
    }

    data class Symbol(val emoji: Emoji) : Suggestion {
        override val insert get() = ":${emoji.name}:"
    }
}

/** Finds people, issues and emoji for what is being typed. [participants] are people who take part already. */
internal class SuggestionSource(private val github: GitHubClient, private val repo: RepoId?, private val participants: List<String>) {
    private var emoji: List<Emoji>? = null

    /** What can be suggested without asking GitHub. */
    fun immediate(query: SuggestionQuery): List<Suggestion> = when (query.kind) {
        SuggestionKind.People -> participants.filter { it.contains(query.text, ignoreCase = true) }
            .sortedBy { !it.startsWith(query.text, ignoreCase = true) }.take(LIMIT).map { Suggestion.Person(it, null, null) }
        SuggestionKind.Issues -> emptyList()
        SuggestionKind.Emoji -> emoji?.matching(query.text, LIMIT)?.map { Suggestion.Symbol(it) }.orEmpty()
    }

    suspend fun find(query: SuggestionQuery): List<Suggestion> = when (query.kind) {
        SuggestionKind.People -> people(query)
        SuggestionKind.Issues -> issues(query.text)
        SuggestionKind.Emoji -> {
            if (emoji == null) emoji = emojiFrom(github.cachedGet<Map<String, String>>("/emojis").first().value)
            immediate(query)
        }
    }

    private suspend fun people(query: SuggestionQuery): List<Suggestion> {
        val data = github.query(
            SuggestPeopleQuery(repo?.owner.orEmpty(), repo?.name.orEmpty(), repo != null, query.text, everywhere = query.text.isNotEmpty()),
        )
        val inRepo = data.repository?.mentionableUsers?.nodes.orEmpty().mapNotNull { it?.suggestedPerson }
        val everywhere = data.search?.nodes.orEmpty().mapNotNull { it?.suggestedPerson }
        return mergePeople(immediate(query), (inRepo + everywhere).map { it.toSuggestion() })
    }

    private suspend fun issues(text: String): List<Suggestion> {
        val repo = repo ?: return emptyList()
        val number = text.toIntOrNull()
        val search = "repo:$repo sort:updated-desc ${if (number == null) text else ""}".trim()
        val data = github.query(SuggestIssuesQuery(repo.owner, repo.name, number ?: 0, number != null, search))
        val exact = data.repository?.issueOrPullRequest?.let { suggestionOf(it.suggestedIssue, it.suggestedPullRequest) }
        val found = data.search.nodes.orEmpty().filterNotNull().mapNotNull { suggestionOf(it.suggestedIssue, it.suggestedPullRequest) }
        // Without a match for a number, recent issues would only be confusing.
        val fitting = found.filter { number == null || "${it.number}".startsWith(text) }
        return (listOfNotNull(exact) + fitting).distinctBy { it.number }.take(LIMIT)
    }

    private fun SuggestedPerson.toSuggestion() = Suggestion.Person(login, name, avatarUrl)

    private fun suggestionOf(issue: SuggestedIssue?, pullRequest: SuggestedPullRequest?): Suggestion.Issue? = when {
        issue != null -> Suggestion.Issue(issue.number, issue.title, issueState(issue))
        pullRequest != null -> Suggestion.Issue(pullRequest.number, pullRequest.title, pullState(pullRequest))
        else -> null
    }

    private fun issueState(issue: SuggestedIssue): SubjectState = when {
        issue.issueState == IssueState.OPEN -> SubjectState.IssueOpen
        issue.stateReason == IssueStateReason.NOT_PLANNED || issue.stateReason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
        else -> SubjectState.IssueClosed
    }

    private fun pullState(pullRequest: SuggestedPullRequest): SubjectState = when (pullRequest.pullState) {
        PullRequestState.MERGED -> SubjectState.PullMerged
        PullRequestState.CLOSED -> SubjectState.PullClosed
        else -> if (pullRequest.isDraft) SubjectState.PullDraft else SubjectState.PullOpen
    }

    companion object {
        const val LIMIT = 8

        /** Keeps the participants in front, with the pictures and names that were [found] for them. */
        fun mergePeople(participants: List<Suggestion>, found: List<Suggestion.Person>): List<Suggestion> {
            val details = found.associateBy { it.login.lowercase() }
            val first = participants.map { person -> (person as? Suggestion.Person)?.let { details[it.login.lowercase()] } ?: person }
            return (first + found).distinctBy { it.insert.lowercase() }.take(LIMIT)
        }
    }
}
