package io.github.kuucheen.bettergithub.feature.discussions.create

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.MetadataActions
import io.github.kuucheen.bettergithub.core.conversation.form.YamlException
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.CreateDiscussionMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.NewDiscussionOptionsQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.SimilarDiscussionsQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.FormFolder
import io.github.kuucheen.bettergithub.feature.discussions.list.DiscussionItem
import io.github.kuucheen.bettergithub.feature.discussions.list.toItem
import io.github.kuucheen.bettergithub.feature.discussions.toUi

/** What a repository offers for new discussions. [forms] belong to the categories with the same slug. */
@Immutable
data class NewDiscussionOptions(
    val repositoryId: String,
    val categories: List<CategoryUi>,
    val forms: Map<String, DiscussionForm>,
    val canCreate: Boolean,
    /** Only people with a role in the repository may set the labels a form asks for. */
    val canTriage: Boolean,
)

internal fun NewDiscussionOptionsQuery.Data.toOptions(): NewDiscussionOptions? {
    val repository = repository ?: return null
    val folder = repository.forms?.formFolder ?: defaults?.forms?.formFolder ?: defaults?.rootForms?.formFolder
    return NewDiscussionOptions(
        repositoryId = repository.id,
        categories = repository.discussionCategories.nodes.orEmpty().mapNotNull { it?.categoryFields?.toUi() },
        forms = folder.forms(),
        canCreate = repository.hasDiscussionsEnabled && !repository.isArchived,
        canTriage = repository.viewerPermission != null && repository.viewerPermission != RepositoryPermission.READ,
    )
}

/** The forms among the files by the slug of their category. GitHub ignores broken ones as well. */
private fun FormFolder?.forms(): Map<String, DiscussionForm> = this?.onTree?.entries.orEmpty().mapNotNull { file ->
    val slug = FORM_FILE.matchEntire(file.name)?.groupValues?.get(1) ?: return@mapNotNull null
    val text = file.`object`?.onBlob?.text ?: return@mapNotNull null
    try {
        slug to DiscussionForm.parse(text)
    } catch (_: YamlException) {
        null
    }
}.toMap()

private val FORM_FILE = Regex("""(.+)\.ya?ml""", RegexOption.IGNORE_CASE)

/** The requests behind the page for new discussions. All functions throw `GitHubException`. */
internal class NewDiscussionApi(private val repo: RepoId, private val github: GitHubClient) {
    /** Returns the number of the new discussion. */
    suspend fun create(options: NewDiscussionOptions, draft: DiscussionDraft): Int {
        val mutation = CreateDiscussionMutation(options.repositoryId, draft.category.id, draft.title.trim(), draft.text())
        val discussion = github.mutate(mutation).createDiscussion?.discussion
            ?: throw GitHubException.Unexpected("GitHub didn't return the new discussion. Check the list before trying again.")
        if (options.canTriage) addLabels(discussion.id, draft.form?.labels.orEmpty())
        return discussion.number
    }

    /** Labels can't be set while creating. The discussion exists by now, so failing here must not look like nothing was saved. */
    private suspend fun addLabels(discussionId: String, names: List<String>) {
        try {
            val labels = names.mapNotNull { name ->
                github.query(RepoLabelsQuery(repo.owner, repo.name, name)).repository?.labels?.nodes.orEmpty()
                    .mapNotNull { it?.labelFields?.toUi() }.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
            if (labels.isNotEmpty()) MetadataActions(github).changeLabels(discussionId, from = emptyList(), to = labels)
        } catch (_: GitHubException) {
            // They can still be added on the page of the discussion, which opens next.
        }
    }

    suspend fun findSimilar(title: String): List<DiscussionItem> {
        val words = title.replace(SEARCH_SYNTAX, " ").trim()
        return github.query(SimilarDiscussionsQuery("repo:$repo $words")).search.nodes.orEmpty().mapNotNull { it?.listDiscussion?.toItem() }
    }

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
