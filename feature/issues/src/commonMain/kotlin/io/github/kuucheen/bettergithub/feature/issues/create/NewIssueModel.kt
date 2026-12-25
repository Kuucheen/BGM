package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.form.explanations
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.NewIssueOptionsQuery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NewIssueModel(private val start: Route.NewIssue, private val github: GitHubClient, private val drafts: DraftStore) : ScreenModel() {
    val repo: RepoId = start.repo
    private val api = NewIssueApi(repo, github)
    private val hasText = start.title != null || start.body != null

    private val _draft = MutableStateFlow<IssueDraft?>(null)

    /** The issue being written, or null while the user chooses a template. */
    val draft: StateFlow<IssueDraft?> = _draft.asStateFlow()

    private val _similar = MutableStateFlow<List<LinkedSubject>>(emptyList())

    /** Issues that seem to be about the same thing as the title. */
    val similar: StateFlow<List<LinkedSubject>> = _similar.asStateFlow()

    private val _rendered = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The HTML for the explanations in a form, by their Markdown. */
    val rendered: StateFlow<Map<String, String>> = _rendered.asStateFlow()

    private var searching: Job? = null

    val options: Loader<NewIssueOptions> = loader {
        github.cachedQuery(NewIssueOptionsQuery(repo.owner, repo.name)).map { cached ->
            val options = cached.value.toOptions() ?: throw GitHubException.NotFound()
            if (_draft.value == null) openFirst(options)
            Cached(options, cached.isFresh)
        }
    }

    /** Skips the list of templates when the link already names one or there are none. */
    private fun openFirst(options: NewIssueOptions) {
        val wanted = options.templates.firstOrNull { it.filename == start.template }
        if (wanted != null || hasText || !options.hasChoice) open(wanted, options)
    }

    /** Starts writing, without a template if [template] is null. */
    fun open(template: IssueTemplate?, options: NewIssueOptions) {
        val (title, body) = when (template) {
            is IssueTemplate.Markdown -> template.title to template.body
            is IssueTemplate.Form -> template.form.title to ""
            null -> "" to ""
        }
        val draft = IssueDraft(
            template = template,
            // Texts from a link must not replace what the user wrote before.
            key = "new-issue${if (hasText) "-from-link" else ""}:$repo:${template?.filename.orEmpty()}",
            drafts = drafts,
            initialTitle = start.title ?: title,
            initialBody = start.body ?: body,
            ignoreStored = hasText,
        )
        _draft.value = draft
        _similar.value = emptyList()
        when (template) {
            is IssueTemplate.Markdown -> draft.extras = IssueExtras(template.labels, template.assignees, type = template.type)
            is IssueTemplate.Form -> prepareForm(template.form, draft, options)
            null -> Unit
        }
    }

    /** Forms only contain names, so the labels and people behind them have to be looked up. */
    private fun prepareForm(form: IssueForm, draft: IssueDraft, options: NewIssueOptions) {
        launchOptional { _rendered.value = api.render(form.elements.explanations()) }
        if (options.canTriage) launchOptional {
            val extras = api.findExtras(form)
            if (draft.extras == IssueExtras()) draft.extras = extras
        }
    }

    private fun launchOptional(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (_: GitHubException) {
                // The form also works with plain explanations, and labels can still be chosen by hand.
            }
        }
    }

    fun chooseTemplate() {
        _draft.value = null
    }

    fun changeTitle(draft: IssueDraft, title: String) {
        draft.changeTitle(title)
        searching?.cancel()
        searching = viewModelScope.launch {
            delay(TYPING_PAUSE)
            _similar.value = try {
                if (title.trim().contains(' ')) api.findSimilar(title) else emptyList()
            } catch (_: GitHubException) {
                emptyList() // Only a hint, and not available on every GitHub server.
            }
        }
    }

    fun create(draft: IssueDraft, options: NewIssueOptions, onCreated: (LinkedSubject) -> Unit) {
        if (!draft.validate()) return showMessage("Please fill in everything that is required")
        action(CREATE) {
            val issue = api.create(options, NewIssue(draft.title, draft.text(), draft.template, draft.extras))
            draft.forget()
            if (viewModelScope.isActive) onCreated(issue)
        }
    }

    companion object {
        const val CREATE = "create"
        private const val TYPING_PAUSE = 700L
    }
}
