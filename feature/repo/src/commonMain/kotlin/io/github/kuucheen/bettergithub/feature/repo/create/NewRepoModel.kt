package io.github.kuucheen.bettergithub.feature.repo.create

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.repo.graphql.TemplateRepositoriesQuery
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class License(val key: String, val name: String)

@Serializable
internal data class CreatedRepo(val fullName: String)

data class Template(val repo: RepoId, val description: String?)

data class NewRepoForm(
    val owner: RepoOwner? = null,
    val name: String = "",
    val description: String = "",
    val isPrivate: Boolean = false,
    val template: RepoId? = null,
    val includeAllBranches: Boolean = false,
    val addReadme: Boolean = false,
    val gitignore: String? = null,
    val license: License? = null,
) {
    val repositoryName: String get() = repositoryName(name)

    val endpoint: String
        get() = when {
            template != null -> "/repos/$template/generate"
            owner?.isOrganization == true -> "/orgs/${owner.login}/repos"
            else -> "/user/repos"
        }

    /** A new repository either copies a template or starts with some generated files, never both. */
    fun toRequest(): JsonObject {
        val description = description.trim().ifEmpty { null }
        return if (template != null) {
            jsonBody(
                "owner" to owner?.login, "name" to repositoryName, "description" to description,
                "private" to isPrivate, "include_all_branches" to includeAllBranches,
            )
        } else {
            jsonBody(
                "name" to repositoryName, "description" to description, "private" to isPrivate,
                "auto_init" to addReadme, "gitignore_template" to gitignore, "license_template" to license?.key,
            )
        }
    }
}

class NewRepoModel(private val github: GitHubClient, templateChoice: TemplateChoice) : ScreenModel() {
    private val _form = MutableStateFlow(NewRepoForm(template = templateChoice.take()))
    val form: StateFlow<NewRepoForm> = _form.asStateFlow()

    private val _created = MutableStateFlow<RepoId?>(null)

    /** Set once the repository exists. */
    val created: StateFlow<RepoId?> = _created.asStateFlow()

    private val nameChecker = RepoNameChecker(viewModelScope, github)
    val nameCheck: StateFlow<NameCheck> = nameChecker.result

    val owners: Loader<List<RepoOwner>> = freshLoader {
        github.repoOwners().also { owners -> if (form.value.owner == null) edit { it.copy(owner = owners.first()) } }
    }

    val licenses: Loader<List<License>> = loader { github.cachedGet<List<License>>("/licenses", "per_page" to 100) }

    val gitignores: Loader<List<String>> = loader { github.cachedGet<List<String>>("/gitignore/templates") }

    private val templateQuery = MutableStateFlow("")
    private val _templates = MutableStateFlow<List<Template>?>(null)

    /** Templates matching the search, at first the user's own. Null while searching. */
    val templates: StateFlow<List<Template>?> = _templates.asStateFlow()

    fun edit(change: (NewRepoForm) -> NewRepoForm) {
        _form.update(change)
        nameChecker.check(form.value.owner?.login, form.value.repositoryName)
    }

    fun searchTemplates(query: String) {
        templateQuery.value = query
    }

    /** Runs as long as the list of templates is open. */
    suspend fun observeTemplates(): Nothing = templateQuery.collectLatest { text ->
        _templates.value = null
        delay(300.milliseconds)
        _templates.value = try {
            findTemplates(text.trim().ifEmpty { "user:${form.value.owner?.login ?: "@me"}" })
        } catch (e: GitHubException) {
            showMessage(e.message)
            emptyList()
        }
    }

    private suspend fun findTemplates(query: String): List<Template> =
        github.query(TemplateRepositoriesQuery("template:true $query")).search.nodes.orEmpty()
            .mapNotNull { node -> node?.onRepository?.let { Template(RepoId(it.owner.login, it.name), it.description) } }

    fun create() {
        val form = form.value
        action(CREATE) {
            val repo = github.post<CreatedRepo>(form.endpoint, form.toRequest())
            _created.value = RepoId.parse(repo.fullName)
        }
    }

    companion object {
        const val CREATE = "create"
    }
}
