package io.github.kuucheen.bettergithub.feature.repo.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.repo.graphql.ForkSourceQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What can be forked and where to. [existing] are the forks the user can already reach. */
data class ForkOptions(
    val source: RepoId,
    val defaultBranch: String?,
    val allowed: Boolean,
    val owners: List<RepoOwner>,
    val existing: List<RepoId>,
)

data class ForkForm(val owner: RepoOwner? = null, val name: String = "", val defaultBranchOnly: Boolean = true)

class ForkModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val _form = MutableStateFlow(ForkForm(name = repo.name))
    val form: StateFlow<ForkForm> = _form.asStateFlow()

    private val _created = MutableStateFlow<RepoId?>(null)
    val created: StateFlow<RepoId?> = _created.asStateFlow()

    private val nameChecker = RepoNameChecker(viewModelScope, github)
    val nameCheck: StateFlow<NameCheck> = nameChecker.result

    val options: Loader<ForkOptions> = freshLoader { loadOptions().also(::suggestOwner) }

    private suspend fun loadOptions(): ForkOptions = coroutineScope {
        val owners = async { github.repoOwners() }
        val source = github.query(ForkSourceQuery(repo.owner, repo.name)).repository ?: throw GitHubException.NotFound()
        ForkOptions(
            source = RepoId(source.owner.login, source.name),
            defaultBranch = source.defaultBranchRef?.name,
            allowed = source.forkingAllowed,
            // GitHub doesn't allow a fork next to the original.
            owners = owners.await().filter { it.login != source.owner.login },
            existing = source.forks.nodes.orEmpty().filterNotNull().map { RepoId(it.owner.login, it.name) },
        )
    }

    private fun suggestOwner(options: ForkOptions) {
        val taken = options.existing.map { it.owner }
        if (form.value.owner == null) edit {
            it.copy(
                owner = options.owners.firstOrNull { owner -> owner.login !in taken } ?: options.owners.firstOrNull(),
            )
        }
    }

    fun edit(change: (ForkForm) -> ForkForm) {
        _form.update(change)
        nameChecker.check(form.value.owner?.login, repositoryName(form.value.name))
    }

    fun create() {
        val form = form.value
        val owner = form.owner ?: return
        action(CREATE) {
            val body = jsonBody(
                "organization" to owner.login.takeIf { owner.isOrganization },
                "name" to repositoryName(form.name),
                "default_branch_only" to form.defaultBranchOnly,
            )
            _created.value = RepoId.parse(github.post<CreatedRepo>("/repos/$repo/forks", body).fullName)
        }
    }

    companion object {
        const val CREATE = "create"
    }
}

@Composable
fun ForkScreen(repo: RepoId, model: ForkModel = koinViewModel(key = "fork:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val created by model.created.collectAsStateWithLifecycle()
    ShowMessages(model)
    LaunchedEffect(created) { created?.let { navigator.replace(Route.Repo(it)) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Create a new fork", subtitle = "$repo", onBack = navigator::back)
        LoadContent(model.options) { options ->
            if (options.allowed && options.owners.isNotEmpty()) {
                ForkForm(options, model)
            } else {
                Blankslate(
                    "This repository can't be forked",
                    description = when {
                        options.allowed -> "You own it, and none of your organizations lets you create repositories."
                        else -> "Its owner doesn't allow forks."
                    },
                    icon = Octicons.RepoForked24,
                )
            }
        }
    }
}

@Composable
private fun ForkForm(options: ForkOptions, model: ForkModel) {
    val navigator = LocalNavigator.current
    val form by model.form.collectAsStateWithLifecycle()
    val nameCheck by model.nameCheck.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val existing = options.existing.firstOrNull { it.owner == form.owner?.login }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(20.dp)) {
        Text(
            "A fork is a copy of a repository. " +
                "Forking a repository allows you to freely experiment with changes without affecting the original project.",
            color = PrimerTheme.colors.foreground.muted,
        )
        FormField("Owner", required = true) { OwnerPicker(options.owners, form.owner, { owner -> model.edit { it.copy(owner = owner) } }) }
        if (existing != null) {
            Banner("You already have a fork of this repository: $existing") {
                Button("View fork", { navigator.replace(Route.Repo(existing)) }, size = ButtonSize.Small)
            }
        }
        RepoNameField(form.name, form.owner?.login, nameCheck) { name -> model.edit { it.copy(name = name) } }
        CheckboxRow(
            "Copy the ${options.defaultBranch ?: "default"} branch only",
            form.defaultBranchOnly,
            { checked -> model.edit { it.copy(defaultBranchOnly = checked) } },
            description = "Contribute back to ${options.source} by adding your own branch.",
        )
        Button(
            "Create fork",
            model::create,
            Modifier.fillMaxWidth(),
            variant = ButtonVariant.Primary,
            enabled = existing == null && repositoryName(form.name).isNotEmpty() && nameCheck != NameCheck.Taken,
            loading = ForkModel.CREATE in running,
        )
    }
}
