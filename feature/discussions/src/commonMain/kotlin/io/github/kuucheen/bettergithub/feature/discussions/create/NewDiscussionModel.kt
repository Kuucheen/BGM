package io.github.kuucheen.bettergithub.feature.discussions.create

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.form.explanations
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.NewDiscussionOptionsQuery
import io.github.kuucheen.bettergithub.feature.discussions.list.DiscussionItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NewDiscussionModel(start: Route.NewDiscussion, private val github: GitHubClient, private val drafts: DraftStore) : ScreenModel() {
    val repo: RepoId = start.repo
    private val api = NewDiscussionApi(repo, github)

    /** The category of the link that opened the screen, until it has been used. */
    private var wantedCategory: String? = start.category

    private val _draft = MutableStateFlow<DiscussionDraft?>(null)

    /** The discussion being written, or null while the user chooses a category. */
    val draft: StateFlow<DiscussionDraft?> = _draft.asStateFlow()

    private val _similar = MutableStateFlow<List<DiscussionItem>>(emptyList())

    /** Discussions that seem to be about the same thing as the title. */
    val similar: StateFlow<List<DiscussionItem>> = _similar.asStateFlow()

    private val _rendered = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The HTML for the explanations in a form, by their Markdown. */
    val rendered: StateFlow<Map<String, String>> = _rendered.asStateFlow()

    private var searching: Job? = null

    val options: Loader<NewDiscussionOptions> = loader {
        github.cachedQuery(NewDiscussionOptionsQuery(repo.owner, repo.name)).map { cached ->
            val options = cached.value.toOptions() ?: throw GitHubException.NotFound()
            options.categories.firstOrNull { it.slug == wantedCategory && !it.isForPolls }?.let {
                wantedCategory = null
                open(it, options)
            }
            Cached(options, cached.isFresh)
        }
    }

    /** Starts writing in a category. */
    fun open(category: CategoryUi, options: NewDiscussionOptions) {
        val form = options.forms[category.slug]
        _draft.value = DiscussionDraft(category, form, "new-discussion:$repo:${category.slug}", drafts)
        _similar.value = emptyList()
        if (form != null) renderExplanations(form)
    }

    private fun renderExplanations(form: DiscussionForm) {
        viewModelScope.launch {
            try {
                _rendered.value = api.render(form.elements.explanations())
            } catch (_: GitHubException) {
                // The form also works with plain explanations.
            }
        }
    }

    fun chooseCategory() {
        _draft.value = null
    }

    fun changeTitle(draft: DiscussionDraft, title: String) {
        draft.changeTitle(title)
        searching?.cancel()
        searching = viewModelScope.launch {
            delay(TYPING_PAUSE)
            _similar.value = try {
                if (title.trim().contains(' ')) api.findSimilar(title) else emptyList()
            } catch (_: GitHubException) {
                emptyList() // Only a hint.
            }
        }
    }

    fun create(draft: DiscussionDraft, options: NewDiscussionOptions, onCreated: (Route) -> Unit) {
        if (!draft.validate()) return showMessage("Please fill in everything that is required")
        action(CREATE) {
            val number = api.create(options, draft)
            draft.forget()
            if (viewModelScope.isActive) onCreated(Route.Discussion(repo, number))
        }
    }

    companion object {
        const val CREATE = "create"
        private const val TYPING_PAUSE = 700L
    }
}
