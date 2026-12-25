package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** What the activity feed can be filtered by. */
enum class ActivityKind(val title: String, val description: String, val icon: ImageVector) {
    Releases("Releases", "Updates of repositories you watch", Octicons.Tag16),
    Repositories("Repositories", "Created or made public", Octicons.Repo16),
    Stars("Stars", "Repositories being starred", Octicons.Star16),
    Forks("Forks", "Repositories being forked", Octicons.RepoForked16),
    PullRequests("Pull requests", "Opened, merged and closed", Octicons.GitPullRequest16),
    Issues("Issues", "Opened and closed", Octicons.IssueOpened16),
    Discussions("Discussions", "Started and answered", Octicons.CommentDiscussion16),
    Comments("Comments and reviews", "On issues and pull requests", Octicons.Comment16),
    Pushes("Pushes", "Commits pushed to a branch", Octicons.RepoPush16),
}

/** What happened to the subject of an event. The texts complete "octocat …" for one and for several subjects. */
enum class ActivityAction(val kind: ActivityKind, val one: String, val many: String) {
    Released(ActivityKind.Releases, "published a release", "published # releases"),
    Created(ActivityKind.Repositories, "created a repository", "created # repositories"),
    MadePublic(ActivityKind.Repositories, "made a repository public", "made # repositories public"),
    Starred(ActivityKind.Stars, "starred a repository", "starred # repositories"),
    Forked(ActivityKind.Forks, "forked a repository", "forked # repositories"),
    PullOpened(ActivityKind.PullRequests, "opened a pull request", "opened # pull requests"),
    PullReopened(ActivityKind.PullRequests, "reopened a pull request", "reopened # pull requests"),
    PullMerged(ActivityKind.PullRequests, "merged a pull request", "merged # pull requests"),
    PullClosed(ActivityKind.PullRequests, "closed a pull request", "closed # pull requests"),
    IssueOpened(ActivityKind.Issues, "opened an issue", "opened # issues"),
    IssueReopened(ActivityKind.Issues, "reopened an issue", "reopened # issues"),
    IssueClosed(ActivityKind.Issues, "closed an issue", "closed # issues"),
    DiscussionStarted(ActivityKind.Discussions, "started a discussion", "started # discussions"),
    DiscussionAnswered(ActivityKind.Discussions, "answered a discussion", "answered # discussions"),
    IssueCommented(ActivityKind.Comments, "commented on an issue", "commented on # issues"),
    PullCommented(ActivityKind.Comments, "commented on a pull request", "commented on # pull requests"),
    PullReviewed(ActivityKind.Comments, "reviewed a pull request", "reviewed # pull requests"),
    PullApproved(ActivityKind.Comments, "approved a pull request", "approved # pull requests"),
    Pushed(ActivityKind.Pushes, "pushed to a branch", "pushed to # branches"),
}

data class ActivityActor(val login: String, val avatarUrl: String)

/** What an event is about. [repo] is where a tap leads to if there is nothing more specific. */
sealed interface ActivitySubject {
    val repo: RepoId

    data class Repository(override val repo: RepoId, val description: String? = null) : ActivitySubject

    data class Release(override val repo: RepoId, val tag: String, val name: String, val isPrerelease: Boolean, val notesHtml: String?) : ActivitySubject

    /** [title] is null for pull requests until it is loaded, because events only contain their number. */
    data class Conversation(
        override val repo: RepoId,
        val number: Int,
        val title: String?,
        val state: SubjectState?,
        val isDiscussion: Boolean = false,
        val commentId: Long? = null,
        val comment: String? = null,
    ) : ActivitySubject

    data class Branch(override val repo: RepoId, val name: String) : ActivitySubject
}

/** One card of the feed: what one or more people did to one or more things. */
data class ActivityItem(
    val id: String,
    val action: ActivityAction,
    val actors: List<ActivityActor>,
    val subjects: List<ActivitySubject>,
    val at: Instant,
) {
    /** The repository all subjects belong to, for actions that happen inside of one. */
    val sharedRepo: RepoId?
        get() = when (action.kind) {
            ActivityKind.Repositories, ActivityKind.Stars, ActivityKind.Forks -> null
            else -> subjects.first().repo
        }
}

private val GROUPING_WINDOW = 24.hours

/** Turns [events], newest first, into cards. Similar events of one day share a card, as on github.com. */
fun groupActivity(events: List<EventResponse>): List<ActivityItem> {
    val singles = events.mapNotNull { it.toItem() }.distinctBy { it.identity() }
    val popular = singles.filter { it.action.isAboutRepository }
        .groupBy { it.action to it.subjects.first().repo }
        .filterValues { items -> items.distinctBy { it.actors.first() }.size > 1 }.keys

    val groups = mutableListOf<ActivityItem>()
    val latestGroup = mutableMapOf<Any, Int>()
    for (item in singles) {
        val key = item.groupKey(isPopular = (item.action to item.subjects.first().repo) in popular)
        val index = latestGroup[key]
        if (index != null && groups[index].at - item.at < GROUPING_WINDOW) {
            groups[index] = groups[index].mergedWith(item)
        } else {
            latestGroup[key] = groups.size
            groups += item
        }
    }
    return groups
}

private val ActivityAction.isAboutRepository get() = kind == ActivityKind.Stars || kind == ActivityKind.Forks

/** Only the latest of several events with the same identity is shown, such as of a pull request that was opened and merged. */
private fun ActivityItem.identity(): Any = when (val subject = subjects.first()) {
    is ActivitySubject.Conversation ->
        if (action.kind == ActivityKind.Comments) listOf(action, subject.repo, subject.number, actors) else listOf(action.kind, subject.repo, subject.number)
    else -> listOf(action, subject, actors)
}

private fun ActivityItem.groupKey(isPopular: Boolean): Any {
    val subject = subjects.first()
    return when {
        isPopular -> listOf(action, subject.repo)
        action.isAboutRepository || action.kind == ActivityKind.Repositories -> listOf(action, actors)
        action.kind == ActivityKind.Comments && subject is ActivitySubject.Conversation -> listOf(action, subject.repo, subject.number)
        action.kind == ActivityKind.Releases -> listOf(action, subject.repo)
        else -> listOf(action, subject.repo, actors)
    }
}

private fun ActivityItem.mergedWith(older: ActivityItem): ActivityItem {
    val sameSubject = when (action.kind) {
        ActivityKind.Comments -> true
        else -> older.subjects.first() in subjects || (action.isAboutRepository && older.subjects.first().repo in subjects.map { it.repo })
    }
    return copy(actors = (actors + older.actors).distinct(), subjects = if (sameSubject) subjects else subjects + older.subjects)
}

private fun EventResponse.toItem(): ActivityItem? {
    val repo = RepoId.parse(repo.name) ?: return null
    val (action, subject) = payload.describe(type, repo) ?: return null
    return ActivityItem(id, action, listOf(ActivityActor(actor.login, actor.avatarUrl)), listOf(subject), createdAt)
}

/** The action and subject of an event, or null for kinds that would only be noise, such as added labels. */
private fun EventPayload.describe(type: String, repo: RepoId): Pair<ActivityAction, ActivitySubject>? = when (type) {
    "WatchEvent" -> ActivityAction.Starred to ActivitySubject.Repository(repo)
    "ForkEvent" -> ActivityAction.Forked to ActivitySubject.Repository(repo)
    "PublicEvent" -> ActivityAction.MadePublic to ActivitySubject.Repository(repo)
    "CreateEvent" -> if (refType == "repository") ActivityAction.Created to ActivitySubject.Repository(repo, description) else null
    "PushEvent" -> ref?.let { ActivityAction.Pushed to ActivitySubject.Branch(repo, it.removePrefix("refs/heads/")) }
    "ReleaseEvent" -> release?.takeIf { action == "published" }?.let {
        val name = it.name?.ifBlank { null } ?: it.tagName
        ActivityAction.Released to ActivitySubject.Release(repo, it.tagName, name, it.prerelease, it.shortDescriptionHtml?.ifBlank { null })
    }
    "PullRequestEvent" -> pullRequest?.let { describePull(action, repo, it.number) }
    "IssuesEvent" -> issue?.let { describeIssue(action, repo, it) }
    "DiscussionEvent" -> discussion?.let { describeDiscussion(action, repo, it) }
    "IssueCommentEvent" -> issue?.takeIf { action == "created" }?.let {
        val subject = ActivitySubject.Conversation(repo, it.number, it.title, it.subjectState, commentId = comment?.id, comment = comment?.body)
        (if (it.pullRequest != null) ActivityAction.PullCommented else ActivityAction.IssueCommented) to subject
    }
    "PullRequestReviewEvent" -> pullRequest?.let {
        val subject = ActivitySubject.Conversation(repo, it.number, title = null, state = null, comment = review?.body?.ifBlank { null })
        (if (review?.state == "approved") ActivityAction.PullApproved else ActivityAction.PullReviewed) to subject
    }
    else -> null
}

private fun describePull(action: String?, repo: RepoId, number: Int): Pair<ActivityAction, ActivitySubject>? {
    val (result, state) = when (action) {
        "opened" -> ActivityAction.PullOpened to null
        "reopened" -> ActivityAction.PullReopened to null
        "merged" -> ActivityAction.PullMerged to SubjectState.PullMerged
        "closed" -> ActivityAction.PullClosed to SubjectState.PullClosed
        else -> return null
    }
    return result to ActivitySubject.Conversation(repo, number, title = null, state = state)
}

private fun describeIssue(action: String?, repo: RepoId, issue: EventIssue): Pair<ActivityAction, ActivitySubject>? {
    val result = when (action) {
        "opened" -> ActivityAction.IssueOpened
        "reopened" -> ActivityAction.IssueReopened
        "closed" -> ActivityAction.IssueClosed
        else -> return null
    }
    return result to ActivitySubject.Conversation(repo, issue.number, issue.title, issue.subjectState)
}

private fun describeDiscussion(action: String?, repo: RepoId, discussion: EventDiscussion): Pair<ActivityAction, ActivitySubject>? {
    val result = when (action) {
        "created" -> ActivityAction.DiscussionStarted
        "answered" -> ActivityAction.DiscussionAnswered
        else -> return null
    }
    return result to ActivitySubject.Conversation(repo, discussion.number, discussion.title, state = null, isDiscussion = true)
}

private val EventIssue.subjectState: SubjectState
    get() = when {
        pullRequest != null -> when {
            pullRequest.mergedAt != null -> SubjectState.PullMerged
            state == "closed" -> SubjectState.PullClosed
            draft -> SubjectState.PullDraft
            else -> SubjectState.PullOpen
        }
        state != "closed" -> SubjectState.IssueOpen
        stateReason == "not_planned" || stateReason == "duplicate" -> SubjectState.IssueNotPlanned
        else -> SubjectState.IssueClosed
    }

/** `octocat`, `octocat and hubot` or `octocat, hubot and 3 others`, followed by what they did. */
fun ActivityItem.sentence(): String = "${actorNames()} ${if (subjects.size == 1) action.one else action.many.replace("#", "${subjects.size}")}"

internal fun ActivityItem.actorNames(): String = when (actors.size) {
    1 -> actors[0].login
    2 -> "${actors[0].login} and ${actors[1].login}"
    3 -> "${actors[0].login}, ${actors[1].login} and 1 other"
    else -> "${actors[0].login}, ${actors[1].login} and ${actors.size - 2} others"
}

internal val pullStates = setOf(SubjectState.PullOpen, SubjectState.PullDraft, SubjectState.PullClosed, SubjectState.PullMerged, SubjectState.PullQueued)

private val htmlComment = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
private val quotedLine = Regex("(?m)^>.*$")
private val markdownImage = Regex("""!\[[^\]]*]\([^)]*\)""")
private val markdownLink = Regex("""\[([^\]]+)]\([^)]*\)""")
private val markdownSyntax = Regex("""[*`#]+|<[^>]+>""")

/** The beginning of a Markdown comment as plain text, without what it quotes. */
internal fun String.asPreview(): String = replace(htmlComment, "").replace(quotedLine, "").replace(markdownImage, "")
    .replace(markdownLink, "$1").replace(markdownSyntax, "").lines().filter { it.isNotBlank() }.joinToString("\n") { it.trim() }
