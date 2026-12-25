package io.github.kuucheen.bettergithub.feature.issues.create

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoIssueTypesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateIssueInput
import io.github.kuucheen.bettergithub.feature.issues.graphql.CreateIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.SimilarIssuesQuery

/** What the user has written and chosen, ready to be sent. */
internal data class NewIssue(val title: String, val body: String, val template: IssueTemplate?, val extras: IssueExtras)

/** The requests behind the page for new issues. All functions throw `GitHubException`. */
internal class NewIssueApi(private val repo: RepoId, private val github: GitHubClient) {
    suspend fun create(options: NewIssueOptions, issue: NewIssue): LinkedSubject {
        val extras = issue.extras.takeIf { options.canTriage } ?: IssueExtras()
        val input = CreateIssueInput(
            repositoryId = options.repositoryId,
            title = issue.title.trim(),
            body = Optional.present(issue.body),
            labelIds = ids(extras.labels) { it.id },
            assigneeIds = ids(extras.assignees) { it.id },
            projectV2Ids = ids(extras.projects) { it.id },
            milestoneId = Optional.presentIfNotNull(extras.milestone?.id),
            issueTypeId = Optional.presentIfNotNull(extras.type?.id),
            // People without a role can't set labels themselves, but GitHub adds the ones of the template for them.
            issueTemplate = Optional.presentIfNotNull((issue.template as? IssueTemplate.Markdown)?.name?.takeIf { !options.canTriage }),
        )
        return github.mutate(CreateIssueMutation(input)).createIssue?.issue?.issueReference?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't return the new issue. Check the list of issues before trying again.")
    }

    private fun <T> ids(items: List<T>, id: (T) -> String): Optional<List<String>?> =
        Optional.presentIfNotNull(items.map(id).ifEmpty { null })

    suspend fun findSimilar(title: String): List<LinkedSubject> {
        val words = title.replace(SEARCH_SYNTAX, " ").trim()
        return github.query(SimilarIssuesQuery("repo:$repo is:issue $words")).search.nodes.orEmpty()
            .mapNotNull { it?.issueReference?.toUi() }
    }

    /** The labels, people and type a form asks for. Names that don't exist in the repository are left out. */
    suspend fun findExtras(form: IssueForm) = IssueExtras(
        labels = form.labels.mapNotNull { name ->
            github.query(RepoLabelsQuery(repo.owner, repo.name, name)).repository?.labels?.nodes.orEmpty()
                .mapNotNull { it?.labelFields?.toUi() }.firstOrNull { it.name.equals(name, ignoreCase = true) }
        },
        assignees = form.assignees.mapNotNull { login ->
            github.query(RepoAssigneesQuery(repo.owner, repo.name, login)).repository?.suggestedActors?.nodes.orEmpty()
                .mapNotNull { it?.actorFields?.toUi() }.firstOrNull { it.login.equals(login, ignoreCase = true) }
        },
        type = form.type?.let { name ->
            github.query(RepoIssueTypesQuery(repo.owner, repo.name)).repository?.issueTypes?.nodes.orEmpty()
                .mapNotNull { it?.issueTypeFields?.toUi() }.firstOrNull { it.name.equals(name, ignoreCase = true) }
        },
    )

    /** Renders all [texts] with a single request. Returns the HTML by text. */
    suspend fun render(texts: List<String>): Map<String, String> {
        if (texts.isEmpty()) return emptyMap()
        val html = github.renderMarkdown(texts.joinToString("\n\n$SEPARATOR\n\n"), context = "$repo").split(SEPARATOR_HTML)
        return if (html.size == texts.size) texts.zip(html).toMap() else emptyMap()
    }

    private companion object {
        val SEARCH_SYNTAX = Regex("""[":()#@]""")
        const val SEPARATOR = "bettergithub-next-text"
        val SEPARATOR_HTML = Regex("<p[^>]*>$SEPARATOR</p>")
    }
}

/** Everything in a form that is written in Markdown. */
internal fun IssueForm.explanations(): List<String> = elements.flatMap { element ->
    when (element) {
        is FormElement.Markdown -> listOf(element.text)
        is FormElement.Field -> listOf(element.description) + (element.input as? FormInput.Checkboxes)?.options.orEmpty().map { it.label }
    }
}.filter { it.isNotBlank() }.distinct()
