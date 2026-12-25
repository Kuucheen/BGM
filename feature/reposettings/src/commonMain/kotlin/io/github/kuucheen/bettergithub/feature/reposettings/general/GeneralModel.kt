package io.github.kuucheen.bettergithub.feature.reposettings.general

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueCreationPolicy
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestCreationPolicy
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryVisibility
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateRepositoryInput
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.GeneralSettingsQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.UpdateRepositoryMutation
import io.github.kuucheen.bettergithub.feature.reposettings.inPath
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

data class GeneralSettings(
    val id: String,
    val name: String,
    val description: String,
    val website: String,
    val topics: List<String>,
    val visibility: RepositoryVisibility,
    val isTemplate: Boolean,
    val isArchived: Boolean,
    val isInOrganization: Boolean,
    val defaultBranch: String?,
    val customPreviewImage: String?,
    val hasWiki: Boolean,
    val hasIssues: Boolean,
    val hasSponsorships: Boolean,
    val hasDiscussions: Boolean,
    val hasProjects: Boolean,
    val hasPullRequests: Boolean,
    val issuePolicy: IssueCreationPolicy?,
    val pullPolicy: PullRequestCreationPolicy?,
    val allowsForking: Boolean,
    val requiresSignoff: Boolean,
    val mergeCommit: Boolean,
    val mergeMessage: MergeMessage?,
    val squash: Boolean,
    val squashMessage: SquashMessage?,
    val rebase: Boolean,
    val suggestsUpdating: Boolean,
    val autoMerge: Boolean,
    val deletesBranches: Boolean,
) {
    val mergeMethods: Int get() = listOf(mergeCommit, squash, rebase).count { it }
}

/** The default texts for merge commits that github.com offers. Each is a pair of settings in the API. */
enum class MergeMessage(val title: String, val apiTitle: String, val apiMessage: String) {
    Default("Default message", "MERGE_MESSAGE", "PR_TITLE"),
    PullTitle("Pull request title", "PR_TITLE", "BLANK"),
    PullTitleAndDescription("Pull request title and description", "PR_TITLE", "PR_BODY"),
}

/** The same for squash merging. */
enum class SquashMessage(val title: String, val apiTitle: String, val apiMessage: String) {
    Default("Default message", "COMMIT_OR_PR_TITLE", "COMMIT_MESSAGES"),
    PullTitle("Pull request title", "PR_TITLE", "BLANK"),
    PullTitleAndCommits("Pull request title and commit details", "PR_TITLE", "COMMIT_MESSAGES"),
    PullTitleAndDescription("Pull request title and description", "PR_TITLE", "PR_BODY"),
}

@Serializable
data class ImmutableReleases(val enabled: Boolean, val enforcedByOwner: Boolean = false)

@Serializable
private data class RenamedRepository(val name: String)

/** Something the open page can't outlive: the repository has another name now, or is gone. */
sealed interface RepoGone {
    data class Renamed(val repo: RepoId) : RepoGone

    data object Deleted : RepoGone
}

class GeneralModel(private val repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo"

    val settings: Loader<GeneralSettings> = loader {
        github.cachedQuery(GeneralSettingsQuery(repo.owner, repo.name)).map { cached ->
            val repository = cached.value.repository ?: throw GitHubException.NotFound()
            Cached(repository.toSettings(), cached.isFresh)
        }
    }

    /** Null when the user may not see this setting. */
    val immutableReleases: Loader<ImmutableReleases?> = freshLoader {
        optional {
            try {
                github.get<ImmutableReleases>("$path/immutable-releases")
            } catch (_: GitHubException.NotFound) {
                // This is how GitHub says that they are not enabled.
                ImmutableReleases(enabled = false)
            }
        }
    }

    private val _gone = MutableStateFlow<RepoGone?>(null)
    val gone: StateFlow<RepoGone?> = _gone.asStateFlow()

    fun rename(name: String) {
        action(RENAME) {
            // GitHub replaces characters it doesn't allow in names.
            val renamed = github.patch<RenamedRepository>(path, jsonBody("name" to name))
            _gone.value = RepoGone.Renamed(RepoId(repo.owner, renamed.name))
        }
    }

    fun setDescription(old: String, new: String) = patch(old, new, { copy(description = it) }, "description" to new)

    fun setWebsite(old: String, new: String) = patch(old, new, { copy(website = it) }, "homepage" to new)

    fun setTopics(old: List<String>, new: List<String>) = settings.change("topics", old, new, { copy(topics = it) }) {
        github.put<Unit>("$path/topics", jsonBody("names" to new))
    }

    fun setDefaultBranch(old: String?, new: String) = patch(old, new, { copy(defaultBranch = it) }, "default_branch" to new)

    fun renameDefaultBranch(old: String, new: String) = settings.change("default_branch", old, new, { copy(defaultBranch = it) }) {
        github.post<Unit>("$path/branches/${old.inPath}/rename", jsonBody("new_name" to new))
    }

    fun setTemplate(on: Boolean) = toggle(on, { copy(isTemplate = it) }, "is_template")
    fun setSignoff(on: Boolean) = toggle(on, { copy(requiresSignoff = it) }, "web_commit_signoff_required")
    fun setForking(on: Boolean) = toggle(on, { copy(allowsForking = it) }, "allow_forking")

    fun setWiki(on: Boolean) = toggle(on, { copy(hasWiki = it) }, "has_wiki")
    fun setIssues(on: Boolean) = toggle(on, { copy(hasIssues = it) }, "has_issues")
    fun setProjects(on: Boolean) = toggle(on, { copy(hasProjects = it) }, "has_projects")
    fun setPullRequests(on: Boolean) = toggle(on, { copy(hasPullRequests = it) }, "has_pull_requests")

    fun setPullPolicy(old: PullRequestCreationPolicy?, new: PullRequestCreationPolicy) =
        patch(old, new, { copy(pullPolicy = it) }, "pull_request_creation_policy" to new.rawValue.lowercase())

    // The REST API can't change the following three.
    fun setSponsorships(id: String, on: Boolean) = settings.change("sponsorships", !on, on, { copy(hasSponsorships = it) }) {
        github.mutate(UpdateRepositoryMutation(UpdateRepositoryInput(repositoryId = id, hasSponsorshipsEnabled = Optional.present(on))))
    }

    fun setDiscussions(id: String, on: Boolean) = settings.change("discussions", !on, on, { copy(hasDiscussions = it) }) {
        github.mutate(UpdateRepositoryMutation(UpdateRepositoryInput(repositoryId = id, hasDiscussionsEnabled = Optional.present(on))))
    }

    fun setIssuePolicy(id: String, old: IssueCreationPolicy?, new: IssueCreationPolicy) =
        settings.change("issue_policy", old, new, { copy(issuePolicy = it) }) {
            github.mutate(UpdateRepositoryMutation(UpdateRepositoryInput(repositoryId = id, issueCreationPolicy = Optional.present(new))))
        }

    fun setMergeCommit(on: Boolean) = toggleMergeMethod(on, { copy(mergeCommit = it) }, "allow_merge_commit")
    fun setSquash(on: Boolean) = toggleMergeMethod(on, { copy(squash = it) }, "allow_squash_merge")
    fun setRebase(on: Boolean) = toggleMergeMethod(on, { copy(rebase = it) }, "allow_rebase_merge")

    fun setMergeMessage(old: MergeMessage?, new: MergeMessage) = patch(
        old, new, { copy(mergeMessage = it) },
        // GitHub only accepts the texts together with the method they belong to.
        "allow_merge_commit" to true, "merge_commit_title" to new.apiTitle, "merge_commit_message" to new.apiMessage,
    )

    fun setSquashMessage(old: SquashMessage?, new: SquashMessage) = patch(
        old, new, { copy(squashMessage = it) },
        "allow_squash_merge" to true, "squash_merge_commit_title" to new.apiTitle, "squash_merge_commit_message" to new.apiMessage,
    )

    fun setSuggestsUpdating(on: Boolean) = toggle(on, { copy(suggestsUpdating = it) }, "allow_update_branch")
    fun setAutoMerge(on: Boolean) = toggle(on, { copy(autoMerge = it) }, "allow_auto_merge")
    fun setDeletesBranches(on: Boolean) = toggle(on, { copy(deletesBranches = it) }, "delete_branch_on_merge")

    fun setImmutableReleases(on: Boolean) = immutableReleases.change("immutable_releases", !on, on, { this?.copy(enabled = it) }) {
        if (on) github.put<Unit>("$path/immutable-releases") else github.delete("$path/immutable-releases")
    }

    fun setVisibility(old: RepositoryVisibility, new: RepositoryVisibility) =
        patch(old, new, { copy(visibility = it) }, "visibility" to new.rawValue.lowercase())

    fun setArchived(on: Boolean) = toggle(on, { copy(isArchived = it) }, "archived")

    fun transfer(newOwner: String, newName: String?) {
        action(TRANSFER) {
            github.post<Unit>("$path/transfer", jsonBody("new_owner" to newOwner, "new_name" to newName))
            showMessage("The transfer to $newOwner has started. People have to accept it by email.")
        }
    }

    fun delete() {
        action(DELETE) {
            github.delete(path)
            _gone.value = RepoGone.Deleted
        }
    }

    private fun toggle(on: Boolean, apply: GeneralSettings.(Boolean) -> GeneralSettings, field: String) = patch(!on, on, apply, field to on)

    private fun toggleMergeMethod(on: Boolean, apply: GeneralSettings.(Boolean) -> GeneralSettings, field: String) {
        if (!on && settings.state.value.valueOrNull?.mergeMethods == 1) {
            showMessage("At least one merge method has to stay allowed.")
        } else {
            toggle(on, apply, field)
        }
    }

    private fun <T> patch(old: T, new: T, apply: GeneralSettings.(T) -> GeneralSettings, vararg fields: Pair<String, Any?>) =
        settings.change(fields.last().first, old, new, apply) { github.patch<Unit>(path, jsonBody(*fields)) }

    companion object {
        const val RENAME = "rename"
        const val TRANSFER = "transfer"
        const val DELETE = "delete"
    }
}

private fun GeneralSettingsQuery.Repository.toSettings() = GeneralSettings(
    id = id,
    name = name,
    description = description.orEmpty(),
    website = homepageUrl.orEmpty(),
    topics = repositoryTopics.nodes.orEmpty().mapNotNull { it?.topic?.name },
    visibility = visibility,
    isTemplate = isTemplate,
    isArchived = isArchived,
    isInOrganization = isInOrganization,
    defaultBranch = defaultBranchRef?.name,
    customPreviewImage = openGraphImageUrl.takeIf { usesCustomOpenGraphImage },
    hasWiki = hasWikiEnabled,
    hasIssues = hasIssuesEnabled,
    hasSponsorships = hasSponsorshipsEnabled,
    hasDiscussions = hasDiscussionsEnabled,
    hasProjects = hasProjectsEnabled,
    hasPullRequests = hasPullRequestsEnabled,
    issuePolicy = issueCreationPolicy,
    pullPolicy = pullRequestCreationPolicy,
    allowsForking = forkingAllowed,
    requiresSignoff = webCommitSignoffRequired,
    mergeCommit = mergeCommitAllowed,
    mergeMessage = MergeMessage.entries.firstOrNull { it.apiTitle == mergeCommitTitle.rawValue && it.apiMessage == mergeCommitMessage.rawValue },
    squash = squashMergeAllowed,
    squashMessage = SquashMessage.entries.firstOrNull {
        it.apiTitle == squashMergeCommitTitle.rawValue && it.apiMessage == squashMergeCommitMessage.rawValue
    },
    rebase = rebaseMergeAllowed,
    suggestsUpdating = allowUpdateBranch,
    autoMerge = autoMergeAllowed,
    deletesBranches = deleteBranchOnMerge,
)
