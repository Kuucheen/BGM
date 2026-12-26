package io.github.kuucheen.bettergithub.core.navigation

/** Translates addresses on github.com to screens. */
object GitHubLinks {
    /** First path segments that belong to GitHub itself and can't be user names. */
    private val reserved = setOf(
        "about", "account", "apps", "blog", "business", "codespaces", "collections", "contact", "copilot", "customer-stories",
        "dashboard", "discussions", "download", "enterprise", "enterprises", "events", "explore", "features", "issues", "join",
        "login", "logout", "marketplace", "mobile", "new", "notifications", "organizations", "orgs", "pricing", "pulls",
        "readme", "search", "security", "sessions", "settings", "signup", "site", "sponsors", "stars", "team", "topics",
        "trending", "users", "watching", "assets", "user-attachments", "models",
    )

    /** What the addresses of comments, inline comments and reviews start with, all behind `#`. */
    private val pullCommentPrefixes = listOf("issuecomment-", "discussion_r", "pullrequestreview-")

    /**
     * The screen for [url], or null if only the website can show it. [host] is the current GitHub host.
     *
     * Branch names may contain slashes, which addresses don't mark. As github.com does in its simplest case, the first
     * segment after `tree` or `blob` is taken as the ref; screens may correct that once they know the branches.
     */
    fun parse(url: String, host: String = "github.com"): Route? {
        val address = url.trim().substringAfter("://").removePrefix("www.")
        val authority = address.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
        val rest = address.drop(authority.length)
        val fragment = rest.substringAfter('#', "")
        val query = rest.substringBefore('#').substringAfter('?', "").split('&').filter { it.isNotEmpty() }
            .associate { it.substringBefore('=') to decode(it.substringAfter('=', ""), plusIsSpace = true) }
        val path = rest.substringBefore('#').substringBefore('?').split('/').filter { it.isNotEmpty() }.map { decode(it) }
        return when (authority) {
            host.lowercase(), "github.com" -> parsePath(path, query, fragment)
            "gist.github.com", "gist.${host.lowercase()}" -> parseGist(path)
            "raw.githubusercontent.com" -> path.takeIf { it.size > 3 }?.let {
                val offset = if (it[2] == "refs" && it.size > 5) 4 else 2
                Route.File(RepoId(it[0], it[1]), it[offset], it.drop(offset + 1).joinToString("/"))
            }
            else -> null
        }
    }

    private fun parseGist(path: List<String>): Route? = when {
        path.isEmpty() -> Route.Gists()
        path.size == 1 && !isGistId(path[0]) -> Route.Gists(path[0])
        else -> path.firstOrNull(::isGistId)?.let { Route.Gist(it) }
    }

    private fun isGistId(text: String) = text.length >= 20 && text.all { it in '0'..'9' || it in 'a'..'f' }

    private fun parsePath(path: List<String>, query: Map<String, String>, fragment: String): Route? {
        val first = path.firstOrNull() ?: return Route.Home
        return when {
            first == "organizations" && path.size < 3 -> null
            first == "orgs" || first == "organizations" -> parseOrg(path)
            first == "users" && path.size >= 4 && path[2] == "projects" ->
                path[3].toIntOrNull()?.let { Route.Project(path[1], it, isOrg = false, view = path.getOrNull(5)?.toIntOrNull()) }
            first == "sponsors" && path.size == 2 -> Route.Sponsors(path[1])
            first == "topics" && path.size == 2 -> Route.Topic(path[1])
            first == "settings" -> parseSettings(path.getOrNull(1))
            first == "copilot" -> parseCopilot(path)
            first == "search" -> Route.Search(query["q"].orEmpty(), searchType(query["type"]))
            path.size == 2 && first == "issues" -> workFilter(path[1])?.let { Route.MyIssues(it) }
            path.size == 2 && first == "pulls" -> workFilter(path[1])?.let { Route.MyPulls(it) }
            path.size == 1 && first in reserved -> when (first) {
                "notifications" -> Route.Inbox
                "explore" -> Route.Explore
                "trending" -> Route.Trending
                "issues" -> Route.MyIssues()
                "pulls" -> Route.MyPulls()
                "discussions" -> Route.MyDiscussions
                "new" -> Route.NewRepo
                "codespaces" -> Route.Codespaces
                else -> null
            }
            first in reserved -> null
            path.size == 1 -> parseUser(first, query["tab"])
            else -> parseRepo(RepoId(first, path[1].removeSuffix(".git")), path.drop(2), query, fragment)
        }
    }

    private fun workFilter(name: String): WorkFilter? = when (name) {
        "created" -> WorkFilter.Created
        "assigned" -> WorkFilter.Assigned
        "mentioned" -> WorkFilter.Mentioned
        "review-requested" -> WorkFilter.ReviewRequested
        else -> null
    }

    private fun parseUser(login: String, tab: String?): Route = when (tab) {
        "repositories" -> Route.UserRepos(login)
        "stars" -> Route.UserStars(login)
        "followers" -> Route.Followers(login)
        "following" -> Route.Following(login)
        "packages" -> Route.Packages(login)
        "projects" -> Route.UserProjects(login)
        else -> Route.User(login)
    }

    private fun parseOrg(path: List<String>): Route? {
        val org = path.getOrNull(1) ?: return null
        return when (path.getOrNull(2)) {
            null, "dashboard" -> Route.User(org)
            "people" -> Route.OrgPeople(org)
            "teams" -> path.getOrNull(3)?.let { Route.Team(org, it) } ?: Route.OrgTeams(org)
            "repositories" -> Route.UserRepos(org)
            "packages" -> Route.Packages(org)
            "projects" -> path.getOrNull(3)?.toIntOrNull()?.let { Route.Project(org, it, isOrg = true, view = path.getOrNull(5)?.toIntOrNull()) }
                ?: Route.UserProjects(org)
            "settings" -> Route.OrgSettings(org, path.drop(3).joinToString("/").ifEmpty { null })
            else -> null
        }
    }

    private fun parseCopilot(path: List<String>): Route? = when (path.getOrNull(1)) {
        "agents" -> if (path.size == 2) Route.AgentTasks() else null
        "spaces" -> path.getOrNull(3)?.toIntOrNull()?.let { Route.CopilotSpace(path[2], it) }
        else -> null
    }

    private fun parseSettings(page: String?): Route? = when (page) {
        null -> Route.Settings
        "profile" -> Route.EditProfile
        "appearance" -> Route.Appearance
        "notifications" -> Route.NotificationSettings
        "emails" -> Route.Emails
        "keys" -> Route.Keys
        "blocked_users" -> Route.BlockedUsers
        "repositories" -> Route.Invitations
        "replies" -> Route.SavedReplies
        "billing" -> Route.Billing
        else -> null
    }

    private fun searchType(type: String?): SearchType? = when (type?.lowercase()) {
        "repositories" -> SearchType.Repositories
        "code" -> SearchType.Code
        "issues" -> SearchType.Issues
        "pullrequests" -> SearchType.PullRequests
        "discussions" -> SearchType.Discussions
        "users" -> SearchType.Users
        "commits" -> SearchType.Commits
        "topics" -> SearchType.Topics
        else -> null
    }

    private fun parseRepo(repo: RepoId, path: List<String>, query: Map<String, String>, fragment: String): Route? {
        val second = path.getOrNull(1)
        val remaining = path.drop(2).joinToString("/")
        fun commentId(prefix: String) = if (fragment.startsWith(prefix)) fragment.removePrefix(prefix).toLongOrNull() else null
        return when (path.firstOrNull()) {
            null -> Route.Repo(repo)
            "tree" -> if (second == null) Route.Repo(repo) else Route.Tree(repo, second.takeIf { it != "HEAD" }, remaining)
            "blob", "raw" -> {
                val lines = Regex("""^L(\d+)(?:C\d+)?(?:-L(\d+))?""").find(fragment)
                if (second == null || remaining.isEmpty()) {
                    null
                } else {
                    Route.File(
                        repo,
                        second.takeIf { it != "HEAD" },
                        remaining,
                        lines?.groupValues?.get(1)?.toIntOrNull(),
                        lines?.groupValues?.get(2)?.toIntOrNull(),
                    )
                }
            }
            "blame" -> if (second == null) null else Route.Blame(repo, second, remaining)
            "edit" -> if (second == null) null else Route.EditFile(repo, second, remaining)
            "new" -> if (second == null) null else Route.EditFile(repo, second, remaining, isNew = true)
            "find" -> Route.FindFile(repo, second)
            "commits" -> Route.Commits(repo, second?.takeIf { it != "HEAD" }, remaining.ifEmpty { null }, query["author"])
            "commit" -> second?.let { Route.Commit(repo, it) }
            "compare" -> path.drop(1).joinToString("/").split("...").let { range ->
                if (range.size == 2) {
                    if (query["expand"] == "1") Route.NewPull(repo, range[0], range[1]) else Route.Compare(repo, range[0], range[1])
                } else {
                    Route.Compare(repo, head = range[0].ifEmpty { null })
                }
            }
            "branches" -> Route.Branches(repo)
            "tags" -> Route.Tags(repo)
            "fork" -> Route.Fork(repo)
            "forks" -> Route.Forks(repo)
            "stargazers" -> Route.Stargazers(repo)
            "watchers" -> Route.Watchers(repo)
            "activity" -> Route.Activity(repo)
            "deployments" -> Route.Deployments(repo)
            "agents" -> Route.AgentTasks(repo)
            "labels" -> second?.let { Route.Issues(repo, "is:open label:\"$it\"") } ?: Route.Labels(repo)
            "milestones" -> Route.Milestones(repo)
            "milestone" -> second?.toIntOrNull()?.let { Route.Milestone(repo, it) }
            "projects" -> Route.RepoProjects(repo)
            "packages" -> Route.Packages(repo.owner, repo.name)
            "wiki" -> Route.Wiki(repo, second)
            "pulse", "community", "graphs", "network" ->
                if (second == "contributors") Route.Contributors(repo) else Route.Insights(repo, path.take(2).joinToString("/"))
            "security" -> if (second == "advisories" && remaining.startsWith("GHSA")) Route.Advisory(repo, remaining) else Route.Security(repo, path.drop(1).joinToString("/").ifEmpty { null })
            "settings" -> Route.RepoSettings(repo, path.drop(1).joinToString("/").ifEmpty { null })
            "releases" -> when (second) {
                "tag" -> remaining.ifEmpty { null }?.let { Route.Release(repo, it) }
                "latest" -> Route.Release(repo)
                "new" -> Route.EditRelease(repo)
                "edit" -> Route.EditRelease(repo, remaining)
                null -> Route.Releases(repo)
                // Direct downloads of release files belong to the browser.
                else -> null
            }
            "issues" -> when {
                second == null -> Route.Issues(repo, query["q"])
                second == "new" -> Route.NewIssue(repo, query["template"], query["title"], query["body"])
                else -> second.toIntOrNull()?.let { Route.Issue(repo, it, commentId("issuecomment-")) }
            }
            "pulls" -> Route.Pulls(repo, query["q"])
            "pull" -> second?.toIntOrNull()?.let { number ->
                when (path.getOrNull(2)) {
                    "commits" -> path.getOrNull(3)?.let { Route.Commit(repo, it) } ?: Route.Pull(repo, number, PullTab.Commits)
                    "checks" -> Route.Pull(repo, number, PullTab.Checks)
                    "files", "changes" -> commentId("r")?.let { Route.Pull(repo, number, commentId = it) } ?: Route.Pull(repo, number, PullTab.Files)
                    else -> Route.Pull(repo, number, commentId = pullCommentPrefixes.firstNotNullOfOrNull(::commentId))
                }
            }
            "actions" -> when (second) {
                "runs" -> path.getOrNull(2)?.toLongOrNull()?.let { run ->
                    when (path.getOrNull(3)) {
                        "job", "jobs" -> path.getOrNull(4)?.toLongOrNull()?.let { Route.Job(repo, run, it) }
                        "attempts" -> Route.WorkflowRun(repo, run, path.getOrNull(4)?.toIntOrNull())
                        else -> Route.WorkflowRun(repo, run)
                    }
                }
                "caches" -> Route.ActionsCaches(repo)
                else -> Route.Actions(repo)
            }
            "discussions" -> when {
                second == null -> Route.Discussions(repo)
                second == "categories" -> Route.Discussions(repo, path.getOrNull(2))
                second == "new" -> Route.NewDiscussion(repo, query["category"])
                else -> second.toIntOrNull()?.let { Route.Discussion(repo, it, commentId("discussioncomment-")) }
            }
            else -> null
        }
    }

    /** Only behind the question mark stands [plusIsSpace] for one. In `src/c++` it is just a plus. */
    private fun decode(text: String, plusIsSpace: Boolean = false): String {
        if ('%' !in text && '+' !in text) return text
        val bytes = ArrayList<Byte>(text.length)
        var index = 0
        while (index < text.length) {
            val hex = if (text[index] == '%') text.drop(index + 1).take(2).takeIf { it.length == 2 }?.toIntOrNull(16) else null
            if (hex != null) {
                bytes += hex.toByte()
                index += 3
            } else {
                val end = text.offsetByCodePoint(index)
                bytes += (if (plusIsSpace && text[index] == '+') " " else text.substring(index, end)).encodeToByteArray().asIterable()
                index = end
            }
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun String.offsetByCodePoint(index: Int): Int =
        if (this[index].isHighSurrogate() && index + 1 < length) index + 2 else index + 1
}
