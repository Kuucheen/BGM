package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.feature.profile.graphql.ActivityQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.ActivityIssue
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.ActivityPull
import io.github.kuucheen.bettergithub.feature.profile.repos.LanguageOption
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Everything somebody did in the month that begins at [start]. */
@Immutable
data class ActivityMonth(val start: LocalDate, val entries: List<ActivityEntry>)

sealed interface ActivityEntry {
    /** "Created 324 commits in 2 repositories". */
    data class Commits(val total: Int, val repoCount: Int, val repos: List<Repo>) : ActivityEntry {
        data class Repo(val repo: RepoId, val commits: Int)
    }

    data class NewRepos(val total: Int, val repos: List<Repo>) : ActivityEntry {
        data class Repo(val repo: RepoId, val isFork: Boolean, val language: LanguageOption?, val createdAt: Instant)
    }

    /** The pull request or issue of the month that got the most comments. */
    data class Popular(val kind: SubjectKind, val subject: ActivitySubject) : ActivityEntry

    /** The other pull requests, issues or reviews, by repository. */
    data class Subjects(val kind: SubjectKind, val total: Int, val repoCount: Int, val groups: List<SubjectGroup>, val afterPopular: Boolean = false) :
        ActivityEntry

    data class Joined(val at: Instant) : ActivityEntry

    data class Private(val count: Int) : ActivityEntry
}

enum class SubjectKind(val singular: String, val plural: String = "${singular}s") {
    Pull("pull request"),
    Issue("issue"),
    Review("pull request"),
}

data class SubjectGroup(val repo: RepoId, val total: Int, val subjects: List<ActivitySubject>)

data class ActivitySubject(
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    val comments: Int,
    val additions: Int = 0,
    val deletions: Int = 0,
    val at: Instant,
)

/** The first line of an entry, worded as on github.com. */
internal val ActivityEntry.headline: String
    get() = when (this) {
        is ActivityEntry.Commits -> "Created ${plural(total, "commit")} in ${plural(repoCount, "repository", "repositories")}"
        is ActivityEntry.NewRepos -> "Created ${plural(total, "repository", "repositories")}"
        is ActivityEntry.Popular -> {
            val comments = if (subject.comments > 0) " that received ${plural(subject.comments, "comment")}" else ""
            "Created ${if (kind == SubjectKind.Issue) "an" else "a"} ${kind.singular} in ${subject.repo}$comments"
        }
        is ActivityEntry.Subjects -> {
            val verb = if (kind == SubjectKind.Review) "Reviewed" else "Opened"
            val other = if (afterPopular) "other " else ""
            "$verb ${formatNumber(total)} $other${if (total == 1) kind.singular else kind.plural} in ${plural(repoCount, "repository", "repositories")}"
        }
        is ActivityEntry.Joined -> "Joined GitHub on ${at.formatDate(alwaysShowYear = true)}"
        is ActivityEntry.Private -> "${plural(count, "contribution")} in private repositories"
    }

internal fun ActivityQuery.ContributionsCollection.toMonth(start: LocalDate) = ActivityMonth(
    start,
    listOfNotNull(
        commits(),
        newRepos(),
        popularPullRequestContribution?.let { ActivityEntry.Popular(SubjectKind.Pull, it.pullRequest.activityPull.toSubject(it.occurredAt)) },
        pulls(),
        reviews(),
        popularIssueContribution?.let { ActivityEntry.Popular(SubjectKind.Issue, it.issue.activityIssue.toSubject(it.occurredAt)) },
        issues(),
        restrictedContributionsCount.takeIf { it > 0 }?.let(ActivityEntry::Private),
        joinedGitHubContribution?.let { ActivityEntry.Joined(it.occurredAt) },
    ),
)

private fun ActivityQuery.ContributionsCollection.commits(): ActivityEntry? {
    if (totalCommitContributions == 0) return null
    val repos = commitContributionsByRepository.mapNotNull { group ->
        RepoId.parse(group.repository.nameWithOwner)?.let { ActivityEntry.Commits.Repo(it, group.contributions.totalCount) }
    }
    return ActivityEntry.Commits(totalCommitContributions, totalRepositoriesWithContributedCommits, repos.sortedByDescending { it.commits })
}

private fun ActivityQuery.ContributionsCollection.newRepos(): ActivityEntry? {
    if (totalRepositoryContributions == 0) return null
    val repos = repositoryContributions.nodes.orEmpty().filterNotNull().mapNotNull { node ->
        val language = node.repository.primaryLanguage?.let { LanguageOption(it.name, it.color) }
        RepoId.parse(node.repository.nameWithOwner)?.let { ActivityEntry.NewRepos.Repo(it, node.repository.isFork, language, node.occurredAt) }
    }
    return ActivityEntry.NewRepos(totalRepositoryContributions, repos)
}

private fun ActivityQuery.ContributionsCollection.pulls(): ActivityEntry? {
    if (totalPullRequestContributions == 0) return null
    val groups = pullRequestContributionsByRepository.mapNotNull { group ->
        val subjects = group.contributions.nodes.orEmpty().filterNotNull().map { it.pullRequest.activityPull.toSubject(it.occurredAt) }
        RepoId.parse(group.repository.nameWithOwner)?.let { SubjectGroup(it, group.contributions.totalCount, subjects) }
    }
    val afterPopular = popularPullRequestContribution != null
    return ActivityEntry.Subjects(SubjectKind.Pull, totalPullRequestContributions, totalRepositoriesWithContributedPullRequests, groups, afterPopular)
}

private fun ActivityQuery.ContributionsCollection.issues(): ActivityEntry? {
    if (totalIssueContributions == 0) return null
    val groups = issueContributionsByRepository.mapNotNull { group ->
        val subjects = group.contributions.nodes.orEmpty().filterNotNull().map { it.issue.activityIssue.toSubject(it.occurredAt) }
        RepoId.parse(group.repository.nameWithOwner)?.let { SubjectGroup(it, group.contributions.totalCount, subjects) }
    }
    val afterPopular = popularIssueContribution != null
    return ActivityEntry.Subjects(SubjectKind.Issue, totalIssueContributions, totalRepositoriesWithContributedIssues, groups, afterPopular)
}

private fun ActivityQuery.ContributionsCollection.reviews(): ActivityEntry? {
    if (totalPullRequestReviewContributions == 0) return null
    val groups = pullRequestReviewContributionsByRepository.mapNotNull { group ->
        val subjects = group.contributions.nodes.orEmpty().filterNotNull().map { it.pullRequest.activityPull.toSubject(it.occurredAt) }
        RepoId.parse(group.repository.nameWithOwner)?.let { SubjectGroup(it, group.contributions.totalCount, subjects) }
    }
    return ActivityEntry.Subjects(SubjectKind.Review, totalPullRequestReviewContributions, totalRepositoriesWithContributedPullRequestReviews, groups)
}

private fun ActivityPull.toSubject(at: Instant) = ActivitySubject(
    repo = RepoId(repository.nameWithOwner.substringBefore('/'), repository.nameWithOwner.substringAfter('/')),
    number = number,
    title = title,
    state = when {
        state == PullRequestState.MERGED -> SubjectState.PullMerged
        state == PullRequestState.CLOSED -> SubjectState.PullClosed
        isDraft -> SubjectState.PullDraft
        else -> SubjectState.PullOpen
    },
    comments = comments.totalCount ?: 0,
    additions = additions,
    deletions = deletions,
    at = at,
)

private fun ActivityIssue.toSubject(at: Instant) = ActivitySubject(
    repo = RepoId(repository.nameWithOwner.substringBefore('/'), repository.nameWithOwner.substringAfter('/')),
    number = number,
    title = title,
    state = when {
        state != IssueState.CLOSED -> SubjectState.IssueOpen
        stateReason == IssueStateReason.NOT_PLANNED || stateReason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
        else -> SubjectState.IssueClosed
    },
    comments = comments.totalCount,
    at = at,
)
