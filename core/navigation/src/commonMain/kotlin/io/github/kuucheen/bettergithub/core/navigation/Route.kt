package io.github.kuucheen.bettergithub.core.navigation

import androidx.navigation3.runtime.NavKey
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import kotlinx.serialization.Serializable

/** `owner/name` of a repository. */
@Serializable
data class RepoId(val owner: String, val name: String) {
    override fun toString(): String = "$owner/$name"

    companion object {
        /** Parses `owner/name`, or returns null when [text] has another form. */
        fun parse(text: String): RepoId? {
            val parts = text.trim().split('/')
            return if (parts.size == 2 && parts.all { it.isNotEmpty() }) RepoId(parts[0], parts[1]) else null
        }
    }
}

/** The tabs of a repository, in the order github.com shows them. */
enum class RepoTab { Code, Issues, Pulls, Discussions, Actions, Projects, Wiki, Security, Insights, Settings }

enum class PullTab { Conversation, Commits, Checks, Files }

enum class SearchType { Repositories, Code, Issues, PullRequests, Discussions, Users, Organizations, Commits, Topics }

/** Lists of the signed-in user's own work, as on github.com/issues and github.com/pulls. */
enum class WorkFilter { Created, Assigned, Mentioned, ReviewRequested, Involved }

/**
 * Every screen of the app. Features only know each other through these keys.
 *
 * [webPath] is the page on github.com that shows the same thing, used for sharing and "Open in browser".
 */
@Serializable
sealed interface Route : NavKey {
    val webPath: String?

    /** Screens that belong to one repository. */
    @Serializable
    sealed interface InRepo : Route {
        val repo: RepoId
    }

    /** Whether this is a page of [repo]. GitHub doesn't care about upper and lower case, and links can have either. */
    fun belongsTo(repo: RepoId): Boolean = this is InRepo && "${this.repo}".equals("$repo", ignoreCase = true)

    // region Tabs and app

    @Serializable data object Home : Route { override val webPath get() = "" }
    @Serializable data object Inbox : Route { override val webPath get() = "notifications" }
    @Serializable data object Explore : Route { override val webPath get() = "explore" }
    @Serializable data object Me : Route { override val webPath get() = null }
    @Serializable data class SignIn(val addAccount: Boolean = false) : Route { override val webPath get() = null }
    @Serializable data object Settings : Route { override val webPath get() = "settings" }
    @Serializable data object Appearance : Route { override val webPath get() = "settings/appearance" }
    @Serializable data object Accounts : Route { override val webPath get() = null }
    @Serializable data object NotificationSettings : Route { override val webPath get() = "settings/notifications" }
    @Serializable data object About : Route { override val webPath get() = null }

    // endregion

    // region Settings of the GitHub account

    @Serializable data object EditProfile : Route { override val webPath get() = "settings/profile" }
    @Serializable data object Emails : Route { override val webPath get() = "settings/emails" }
    @Serializable data object Keys : Route { override val webPath get() = "settings/keys" }
    @Serializable data object BlockedUsers : Route { override val webPath get() = "settings/blocked_users" }
    @Serializable data object SocialAccounts : Route { override val webPath get() = "settings/profile" }
    @Serializable data object Invitations : Route { override val webPath get() = "settings/repositories" }
    @Serializable data object SavedReplies : Route { override val webPath get() = "settings/replies" }
    @Serializable data object Billing : Route { override val webPath get() = "settings/billing/summary" }

    // endregion

    // region Copilot and codespaces

    /** Tasks given to Copilot's coding agent. A null [repo] lists the tasks of all repositories. */
    @Serializable data class AgentTasks(val repo: RepoId? = null) : Route { override val webPath get() = if (repo != null) "$repo/agents" else "copilot/agents" }
    @Serializable data class AgentTask(val repo: RepoId?, val taskId: String) : Route { override val webPath get() = "copilot/agents" }
    @Serializable data class CopilotSpaces(val login: String, val isOrg: Boolean = false) : Route { override val webPath get() = "copilot/spaces" }
    @Serializable data class CopilotSpace(val login: String, val number: Int, val isOrg: Boolean = false) : Route { override val webPath get() = "copilot/spaces/$login/$number" }
    @Serializable data object Codespaces : Route { override val webPath get() = "codespaces" }

    // endregion

    // region My work

    @Serializable data class MyIssues(val filter: WorkFilter = WorkFilter.Assigned) : Route { override val webPath get() = "issues" }
    @Serializable data class MyPulls(val filter: WorkFilter = WorkFilter.Created) : Route { override val webPath get() = "pulls" }
    @Serializable data object MyDiscussions : Route { override val webPath get() = "discussions" }

    // endregion

    // region People and organizations

    /** A person or an organization; the screen finds out which. */
    @Serializable data class User(val login: String) : Route { override val webPath get() = login }
    @Serializable data class UserRepos(val login: String) : Route { override val webPath get() = "$login?tab=repositories" }
    @Serializable data class UserStars(val login: String) : Route { override val webPath get() = "$login?tab=stars" }
    @Serializable data class StarList(val login: String, val listId: String, val name: String) : Route { override val webPath get() = "$login?tab=stars" }
    @Serializable data class Followers(val login: String) : Route { override val webPath get() = "$login?tab=followers" }
    @Serializable data class Following(val login: String) : Route { override val webPath get() = "$login?tab=following" }
    @Serializable data class Sponsors(val login: String) : Route { override val webPath get() = "sponsors/$login" }
    @Serializable data class Organizations(val login: String) : Route { override val webPath get() = login }
    @Serializable data class Packages(val login: String, val repo: String? = null) : Route { override val webPath get() = if (repo != null) "$login/$repo/packages" else "$login?tab=packages" }
    @Serializable data class Package(val login: String, val type: String, val name: String) : Route { override val webPath get() = "$login?tab=packages" }
    @Serializable data class OrgPeople(val org: String) : Route { override val webPath get() = "orgs/$org/people" }
    @Serializable data class OrgTeams(val org: String) : Route { override val webPath get() = "orgs/$org/teams" }
    @Serializable data class Team(val org: String, val slug: String) : Route { override val webPath get() = "orgs/$org/teams/$slug" }
    @Serializable data class OrgSettings(val org: String, val section: String? = null) : Route { override val webPath get() = "organizations/$org/settings/profile" }

    // endregion

    // region Repository: code

    @Serializable data class Repo(override val repo: RepoId) : InRepo { override val webPath get() = "$repo" }

    /** The files of a folder. A null [ref] means the default branch, an empty [path] the root. */
    @Serializable data class Tree(override val repo: RepoId, val ref: String? = null, val path: String = "") : InRepo { override val webPath get() = "$repo/tree/${ref.inPath()}/${path.encodePath()}".trimEnd('/') }
    @Serializable data class File(override val repo: RepoId, val ref: String? = null, val path: String, val firstLine: Int? = null, val lastLine: Int? = null) : InRepo {
        override val webPath get() = "$repo/blob/${ref.inPath()}/${path.encodePath()}" + (firstLine?.let { "#L$it" }.orEmpty()) + (lastLine?.let { "-L$it" }.orEmpty())
    }
    @Serializable data class Blame(override val repo: RepoId, val ref: String?, val path: String) : InRepo { override val webPath get() = "$repo/blame/${ref.inPath()}/${path.encodePath()}" }

    /** Edits the file at [path], or creates a new one in that folder when [isNew]. */
    @Serializable data class EditFile(override val repo: RepoId, val ref: String?, val path: String, val isNew: Boolean = false) : InRepo { override val webPath get() = "$repo/${if (isNew) "new" else "edit"}/${ref.inPath()}/${path.encodePath()}" }
    @Serializable data class FindFile(override val repo: RepoId, val ref: String? = null) : InRepo { override val webPath get() = "$repo/find/${ref.inPath()}" }
    @Serializable data class Commits(override val repo: RepoId, val ref: String? = null, val path: String? = null, val author: String? = null) : InRepo { override val webPath get() = "$repo/commits/${ref.inPath()}/${path.orEmpty().encodePath()}".trimEnd('/') }
    @Serializable data class Commit(override val repo: RepoId, val sha: String) : InRepo { override val webPath get() = "$repo/commit/$sha" }
    @Serializable data class Compare(override val repo: RepoId, val base: String? = null, val head: String? = null) : InRepo { override val webPath get() = if (base != null && head != null) "$repo/compare/${base.encodePath()}...${head.encodePath()}" else "$repo/compare" }
    @Serializable data class Branches(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/branches" }
    @Serializable data class Tags(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/tags" }

    // endregion

    // region Repository: everything around the code

    @Serializable data object NewRepo : Route { override val webPath get() = "new" }
    @Serializable data class Fork(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/fork" }
    @Serializable data class Forks(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/forks" }
    @Serializable data class Stargazers(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/stargazers" }
    @Serializable data class Watchers(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/watchers" }
    @Serializable data class Contributors(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/graphs/contributors" }
    @Serializable data class Activity(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/activity" }
    @Serializable data class Releases(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/releases" }

    /** One release. A null [tag] means the latest. */
    @Serializable data class Release(override val repo: RepoId, val tag: String? = null) : InRepo { override val webPath get() = if (tag != null) "$repo/releases/tag/${tag.encodePath()}" else "$repo/releases/latest" }
    @Serializable data class EditRelease(override val repo: RepoId, val tag: String? = null) : InRepo { override val webPath get() = if (tag != null) "$repo/releases/edit/${tag.encodePath()}" else "$repo/releases/new" }
    @Serializable data class Deployments(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/deployments" }
    @Serializable data class Wiki(override val repo: RepoId, val page: String? = null) : InRepo { override val webPath get() = if (page != null) "$repo/wiki/$page" else "$repo/wiki" }
    /** Statistics. [topic] is the address of one of them, such as `graphs/traffic`. */
    @Serializable data class Insights(override val repo: RepoId, val topic: String? = null) : InRepo { override val webPath get() = "$repo/${topic ?: "pulse"}" }

    /** [page] continues the address, such as `dependabot/5`. */
    @Serializable data class Security(override val repo: RepoId, val page: String? = null) : InRepo { override val webPath get() = "$repo/security" + page?.let { "/$it" }.orEmpty() }
    @Serializable data class Advisory(override val repo: RepoId, val ghsaId: String) : InRepo { override val webPath get() = "$repo/security/advisories/$ghsaId" }
    @Serializable data class RepoSettings(override val repo: RepoId, val section: String? = null) : InRepo { override val webPath get() = "$repo/settings" }

    // endregion

    // region Issues

    /** [query] uses GitHub's search syntax, such as `is:open label:bug`. */
    @Serializable data class Issues(override val repo: RepoId, val query: String? = null) : InRepo { override val webPath get() = "$repo/issues" }

    /** An issue. [commentId] is the numeric id from links ending in `#issuecomment-123`. */
    @Serializable data class Issue(override val repo: RepoId, val number: Int, val commentId: Long? = null) : InRepo { override val webPath get() = "$repo/issues/$number" + (commentId?.let { "#issuecomment-$it" }.orEmpty()) }
    @Serializable data class NewIssue(override val repo: RepoId, val template: String? = null, val title: String? = null, val body: String? = null) : InRepo { override val webPath get() = "$repo/issues/new/choose" }
    @Serializable data class Labels(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/labels" }
    @Serializable data class Milestones(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/milestones" }
    @Serializable data class Milestone(override val repo: RepoId, val number: Int) : InRepo { override val webPath get() = "$repo/milestone/$number" }

    // endregion

    // region Pull requests

    @Serializable data class Pulls(override val repo: RepoId, val query: String? = null) : InRepo { override val webPath get() = "$repo/pulls" }
    @Serializable data class Pull(override val repo: RepoId, val number: Int, val tab: PullTab = PullTab.Conversation, val commentId: Long? = null) : InRepo {
        override val webPath get() = "$repo/pull/$number" + when (tab) {
            PullTab.Conversation -> commentId?.let { "#issuecomment-$it" }.orEmpty()
            PullTab.Commits -> "/commits"
            PullTab.Checks -> "/checks"
            PullTab.Files -> "/files"
        }
    }
    @Serializable data class NewPull(override val repo: RepoId, val base: String? = null, val head: String? = null) : InRepo { override val webPath get() = if (base != null && head != null) "$repo/compare/${base.encodePath()}...${head.encodePath()}?expand=1" else "$repo/compare" }

    // endregion

    // region Actions

    @Serializable data class Actions(override val repo: RepoId, val workflowId: Long? = null) : InRepo { override val webPath get() = "$repo/actions" }
    @Serializable data class WorkflowRun(override val repo: RepoId, val runId: Long, val attempt: Int? = null) : InRepo { override val webPath get() = "$repo/actions/runs/$runId" + (attempt?.let { "/attempts/$it" }.orEmpty()) }
    @Serializable data class Job(override val repo: RepoId, val runId: Long, val jobId: Long) : InRepo { override val webPath get() = "$repo/actions/runs/$runId/job/$jobId" }
    @Serializable data class ActionsCaches(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/actions/caches" }
    @Serializable data class ActionsRunners(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/settings/actions/runners" }

    // endregion

    // region Discussions

    @Serializable data class Discussions(override val repo: RepoId, val category: String? = null) : InRepo { override val webPath get() = "$repo/discussions" + (category?.let { "/categories/$it" }.orEmpty()) }
    @Serializable data class Discussion(override val repo: RepoId, val number: Int, val commentId: Long? = null) : InRepo { override val webPath get() = "$repo/discussions/$number" + (commentId?.let { "#discussioncomment-$it" }.orEmpty()) }
    @Serializable data class NewDiscussion(override val repo: RepoId, val category: String? = null) : InRepo { override val webPath get() = "$repo/discussions/new/choose" }

    // endregion

    // region Projects

    @Serializable data class RepoProjects(override val repo: RepoId) : InRepo { override val webPath get() = "$repo/projects" }
    @Serializable data class UserProjects(val login: String) : Route { override val webPath get() = "$login?tab=projects" }

    /** A project board of a user or organization. [view] is the number from `/views/2`. */
    @Serializable data class Project(val owner: String, val number: Int, val isOrg: Boolean? = null, val view: Int? = null) : Route { override val webPath get() = "${if (isOrg == false) "users" else "orgs"}/$owner/projects/$number" + (view?.let { "/views/$it" }.orEmpty()) }

    // endregion

    // region Search and explore

    /** [startEditing] pre-fills the field without submitting the query or adding it to history. */
    @Serializable data class Search(val query: String = "", val type: SearchType? = null, val startEditing: Boolean = false) : Route {
        override val webPath get() = "search?q=" + query.encodeQuery()
    }
    @Serializable data object Trending : Route { override val webPath get() = "trending" }
    @Serializable data class Topic(val name: String) : Route { override val webPath get() = "topics/$name" }

    // endregion

    // region Gists

    @Serializable data class Gists(val login: String? = null) : Route { override val webPath get() = null }
    @Serializable data class Gist(val id: String) : Route { override val webPath get() = null }
    @Serializable data class EditGist(val id: String? = null) : Route { override val webPath get() = null }

    // endregion
}

/** The branch, tag or commit in an address. `HEAD` stands for the default branch. */
private fun String?.inPath(): String = this?.encodePath() ?: "HEAD"

private fun String.encodeQuery(): String = encodeSegment().replace("%20", "+")
