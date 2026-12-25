package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.list.choose
import kotlinx.coroutines.isActive

/** Chooses two branches, compares them and opens a pull request between them. */
class NewPullModel(private val route: Route.NewPull, github: GitHubClient, drafts: DraftStore) : ScreenModel() {
    private val api = NewPullApi(github)
    private val bases = mutableMapOf<RepoId, BaseRepo>()

    /** The chosen branches. Null until the page has loaded for the first time. */
    private var choice: Pair<PullSide, PullSide?>? = null

    val draft = PullDraft(drafts)
    val page: Loader<NewPullPage> = freshLoader { load() }

    private suspend fun loadBase(repo: RepoId): BaseRepo = bases[repo] ?: api.loadBase(repo).also { bases[repo] = it }

    private suspend fun load(): NewPullPage {
        val (base, head) = choice ?: firstChoice().also { choice = it }
        val page = NewPullPage(loadBase(base.repo), base.branch, head)
        if (head == null || head == base) return page
        return try {
            val comparison = api.compare(base, head)
            val onlyCommit = comparison.commits.singleOrNull()?.message
            draft.open(
                "${base.repo}:${base.branch}...${head.nameIn(base.repo)}",
                suggestPullText(onlyCommit, head.branch, page.base.defaultTemplate?.body),
            )
            page.copy(comparison = comparison)
        } catch (_: GitHubException.NotFound) {
            page.copy(problem = "${base.branch} and ${head.branch} have no commits in common, or one of them doesn't exist.")
        }
    }

    /** From a fork, changes usually go to the original repository. */
    private suspend fun firstChoice(): Pair<PullSide, PullSide?> {
        val own = loadBase(route.repo)
        val head = route.head?.let { PullSide.parse(it, route.repo) }
        val base = route.base?.let { PullSide.parse(it, route.repo) } ?: (own.parent ?: own.own).let { target ->
            PullSide(target.repo, target.defaultBranch ?: throw GitHubException.Validation("This repository is empty."))
        }
        return base to (head ?: own.takeIf { it.parent != null }?.own?.let { fork -> fork.defaultBranch?.let { PullSide(fork.repo, it) } })
    }

    fun chooseBase(repo: NetworkRepo) = choose(PullSide(repo.repo, repo.defaultBranch ?: "main"), choice?.second)

    fun chooseBaseBranch(branch: String) = choice?.let { (base, head) -> choose(base.copy(branch = branch), head) }

    fun chooseHead(head: PullSide) = choice?.let { (base, _) -> choose(base, head) }

    private fun choose(base: PullSide, head: PullSide?) {
        choice = base to head
        page.update { NewPullPage(bases[base.repo] ?: it.base, base.branch, head) }
        page.refresh()
    }

    fun useTemplate(template: PullTemplate) = draft.changeBody(template.body.trim())

    fun create(page: NewPullPage, onCreated: (SubjectRef) -> Unit) = action(CREATE) {
        val pull = api.create(page, draft)
        draft.clear()
        try {
            if (page.base.canTriage) api.saveExtras(pull, draft.extras)
        } catch (e: GitHubException) {
            showMessage("The pull request was created, but not all of its details were saved. ${e.message}")
        }
        if (viewModelScope.isActive) onCreated(pull)
    }

    companion object {
        const val CREATE = "create"
    }
}
