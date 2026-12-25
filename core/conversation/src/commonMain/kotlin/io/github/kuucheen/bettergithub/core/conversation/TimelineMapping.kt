package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ActorFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueFieldOption
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueTimelineItem
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.PullTimelineItem
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.TimelineItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.LockReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.UserBlockDuration
import kotlin.time.Instant

/**
 * Turns an item of `Issue.timelineItems` into an entry. [number] is the number of the issue itself.
 * Returns null for events that are not shown, such as somebody subscribing.
 */
fun IssueTimelineItem.toEntry(number: Int): TimelineEntry? = timelineItem?.let { TimelineMapper(number, SubjectKind.Issue).map(it) }

/** Turns an item of `PullRequest.timelineItems` into an entry. [number] is the number of the pull request itself. */
fun PullTimelineItem.toEntry(number: Int): TimelineEntry? =
    onPullRequestRevisionMarker?.let { TimelineEntry.NewChanges("seen:${it.lastSeenCommit.oid}", it.createdAt, it.lastSeenCommit.oid) }
        ?: timelineItem?.let { TimelineMapper(number, SubjectKind.PullRequest).map(it) }

/** The sentences follow the wording of github.com. */
private class TimelineMapper(private val number: Int, private val kind: SubjectKind) {
    private val thisSubject = if (kind == SubjectKind.PullRequest) "this pull request" else "this issue"

    fun map(item: TimelineItem): TimelineEntry? = with(item) {
        content() ?: metadataEvent() ?: stateEvent() ?: linkEvent() ?: projectEvent() ?: branchEvent() ?: mergeEvent()
    }

    private fun TimelineItem.content(): TimelineEntry? {
        onIssueComment?.let { return TimelineEntry.Comment(it.commentFields.toUi()) }
        onPullRequestReview?.let { review ->
            val comment = review.commentFields.toUi()
            val fields = review.reviewFields
            return TimelineEntry.Review(
                comment = comment,
                state = fields.state,
                submittedAt = fields.submittedAt ?: comment.createdAt,
                commentCount = fields.comments.totalCount,
                commitOid = fields.commit?.oid,
                teams = fields.onBehalfOf.nodes.orEmpty().mapNotNull { it?.name },
                authorHasWriteAccess = fields.authorCanPushToRepository,
            )
        }
        onPullRequestCommit?.let {
            val commit = it.pushedCommit.commitReference.toUi()
            return TimelineEntry.Commits(id, commit.committedAt, listOf(commit))
        }
        onPullRequestCommitCommentThread?.let { thread ->
            val comments = thread.comments.nodes.orEmpty().mapNotNull { it?.commentFields?.toUi() }
            val first = comments.firstOrNull() ?: return null
            return TimelineEntry.CommitThread(id, first.createdAt, thread.pushedCommit.commitReference.toUi(), thread.path, comments)
        }
        return null
    }

    /** Labels, people, milestones, types and fields. */
    private fun TimelineItem.metadataEvent(): TimelineEntry? {
        onLabeledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(
                TimelineChange.Labels(listOf(it.label.labelFields.toUi()), emptyList()),
            )
        }
        onUnlabeledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(
                TimelineChange.Labels(emptyList(), listOf(it.label.labelFields.toUi())),
            )
        }
        onAssignedEvent?.let {
            val assignee = it.assignee?.actorFields?.toUi() ?: ActorUi.Ghost
            return source(it.createdAt, it.actor?.actorFields).entry(TimelineChange.Assignees(listOf(assignee), emptyList()))
        }
        onUnassignedEvent?.let {
            val assignee = it.assignee?.actorFields?.toUi() ?: ActorUi.Ghost
            return source(it.createdAt, it.actor?.actorFields).entry(TimelineChange.Assignees(emptyList(), listOf(assignee)))
        }
        onReviewRequestedEvent?.let {
            val reviewer = it.requestedReviewer?.reviewerFields?.toUi() ?: ActorUi.Ghost
            return source(it.createdAt, it.actor?.actorFields).entry(TimelineChange.ReviewRequests(listOf(reviewer), emptyList()))
        }
        onReviewRequestRemovedEvent?.let {
            val reviewer = it.requestedReviewer?.reviewerFields?.toUi() ?: ActorUi.Ghost
            return source(it.createdAt, it.actor?.actorFields).entry(TimelineChange.ReviewRequests(emptyList(), listOf(reviewer)))
        }
        onMilestonedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Milestone16) {
                text("added this to the "); strong(it.milestoneTitle); text(" milestone")
            }
        }
        onDemilestonedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Milestone16) {
                text("removed this from the "); strong(it.milestoneTitle); text(" milestone")
            }
        }
        onIssueTypeAddedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.IssueOpened16) {
                text("added the "); strong(it.issueType?.issueTypeFields?.name.orEmpty()); text(" issue type")
            }
        }
        onIssueTypeRemovedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.IssueOpened16) {
                text("removed the "); strong(it.issueType?.issueTypeFields?.name.orEmpty()); text(" issue type")
            }
        }
        onIssueTypeChangedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.IssueOpened16) {
                text("changed the issue type from "); strong(it.prevIssueType?.issueTypeFields?.name.orEmpty())
                text(" to "); strong(it.issueType?.issueTypeFields?.name.orEmpty())
            }
        }
        onIssueFieldAddedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.SingleSelect16) {
                text("set "); strong(it.issueField?.issueFieldName?.onIssueFieldCommon?.name ?: "a field"); text(" to ")
                strong(fieldValue(it.value, it.options?.map { option -> option.issueFieldOption }))
            }
        }
        onIssueFieldChangedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.SingleSelect16) {
                text("changed "); strong(it.issueField?.issueFieldName?.onIssueFieldCommon?.name ?: "a field"); text(" from ")
                strong(fieldValue(it.previousValue, it.previousOptions?.map { option -> option.issueFieldOption })); text(" to ")
                strong(fieldValue(it.newValue, it.newOptions?.map { option -> option.issueFieldOption }))
            }
        }
        onIssueFieldRemovedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.SingleSelect16) {
                text("cleared "); strong(it.issueField?.issueFieldName?.onIssueFieldCommon?.name ?: "a field")
            }
        }
        return null
    }

    /** Title, open and closed, locked, pinned, moved elsewhere. */
    private fun TimelineItem.stateEvent(): TimelineEntry? {
        onRenamedTitleEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Pencil16) {
                text("changed the title "); struck(it.previousTitle); text(" "); strong(it.currentTitle)
            }
        }
        onClosedEvent?.let { return closed(it) }
        onReopenedEvent?.let {
            val icon = if (kind == SubjectKind.PullRequest) Octicons.GitPullRequest16 else Octicons.IssueReopened16
            return source(it.createdAt, it.actor?.actorFields).entry(icon, EventTone.Open) { text("reopened this") }
        }
        onLockedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Lock16) {
                text("locked")
                it.lockReason?.title?.let { reason -> text(" as "); strong(reason) }
                text(" and limited conversation to collaborators")
            }
        }
        onUnlockedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Key16) { text("unlocked this conversation") }
        }
        onPinnedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Pin16) { text("pinned $thisSubject") }
        }
        onUnpinnedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.PinSlash16) { text("unpinned $thisSubject") }
        }
        onIssueCommentPinnedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Pin16) {
                text("pinned "); it.issueComment?.let { comment -> link("a comment", comment.url) } ?: text("a comment")
                it.issueComment?.author?.let { author -> text(" from "); strong(author.login) }
            }
        }
        onIssueCommentUnpinnedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.PinSlash16) {
                text("unpinned "); it.issueComment?.let { comment -> link("a comment", comment.url) } ?: text("a comment")
                it.issueComment?.author?.let { author -> text(" from "); strong(author.login) }
            }
        }
        onCommentDeletedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.X16) {
                text("deleted a comment from "); actor(it.deletedCommentAuthor?.actorFields?.toUi() ?: ActorUi.Ghost)
            }
        }
        onUserBlockedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.CircleSlash16) {
                text("blocked "); actor(it.blockedUser?.actorFields?.toUi() ?: ActorUi.Ghost); text(it.blockDuration.suffix)
            }
        }
        onTransferredEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.ArrowRight16) {
                text("transferred this issue"); it.fromRepository?.let { from -> text(" from "); strong(from.nameWithOwner) }
            }
        }
        onConvertedToDiscussionEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.CommentDiscussion16) {
                text("converted this issue into a discussion")
                it.discussion?.let { discussion -> text(" "); link("${discussion.title} #${discussion.number}", discussion.url) }
            }
        }
        onReadyForReviewEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Eye16) {
                text("marked this pull request as ready for review")
            }
        }
        onConvertToDraftEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitPullRequestDraft16) {
                text("marked this pull request as draft")
            }
        }
        onArchivedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Archive16) { text("archived this pull request") }
        }
        onUnarchivedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Archive16) { text("unarchived this pull request") }
        }
        return null
    }

    private fun TimelineItem.closed(event: TimelineItem.OnClosedEvent): TimelineEntry {
        val reason = event.stateReason
        val duplicateOf = event.duplicateOf?.subjectReference?.toUi()
        val closer = event.closer
        val (icon, tone) = when {
            kind == SubjectKind.PullRequest -> Octicons.GitPullRequestClosed16 to EventTone.Closed
            reason == IssueStateReason.NOT_PLANNED || reason == IssueStateReason.DUPLICATE -> Octicons.Skip16 to EventTone.Neutral
            else -> Octicons.IssueClosed16 to EventTone.Done
        }
        return source(event.createdAt, event.actor?.actorFields).entry(icon, tone, listOfNotNull(duplicateOf)) {
            text("closed this")
            if (kind == SubjectKind.Issue) {
                when (reason) {
                    IssueStateReason.COMPLETED -> { text(" as "); strong("completed") }
                    IssueStateReason.NOT_PLANNED -> { text(" as "); strong("not planned") }
                    IssueStateReason.DUPLICATE -> { text(" as a "); strong("duplicate"); if (duplicateOf != null) text(" of") }
                    else -> Unit
                }
            }
            closer?.subjectReference?.toUi()?.let { text(" in "); link("#${it.number}", it.url) }
            closer?.onCommit?.commitReference?.let { text(" in "); code(it.abbreviatedOid, it.url) }
            closer?.onProjectV2?.let { text(" by moving it in "); link(it.title, it.url) }
        }
    }

    /** Mentions and relations to other issues and pull requests. */
    private fun TimelineItem.linkEvent(): TimelineEntry? {
        onCrossReferencedEvent?.let {
            // Mentions in repositories the viewer can't see have no source.
            val subject = it.source.subjectReference?.toUi() ?: return null
            val source = source(it.createdAt, it.actor?.actorFields)
            if (!it.willCloseTarget) return source.entry(TimelineChange.Mentions(listOf(subject)))
            return source.entry(Octicons.Link16, subjects = listOf(subject)) { text("linked a pull request that will close this issue") }
        }
        onReferencedEvent?.let {
            val commit = it.commit?.commitReference?.toUi() ?: return null
            return source(it.createdAt, it.actor?.actorFields).entry(TimelineChange.CommitMentions(listOf(commit)))
        }
        onConnectedEvent?.let {
            val subject = it.subject.subjectReference?.toUi()
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Link16, subjects = listOfNotNull(subject)) {
                text(
                    if (kind == SubjectKind.PullRequest) "linked an issue that may be closed by this pull request"
                    else "linked a pull request that will close this issue",
                )
            }
        }
        onDisconnectedEvent?.let {
            val subject = it.subject.subjectReference?.toUi()
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Unlink16, subjects = listOfNotNull(subject)) {
                text(if (kind == SubjectKind.PullRequest) "removed a link to an issue" else "removed a link to a pull request")
            }
        }
        onMarkedAsDuplicateEvent?.let {
            val canonical = it.canonical?.subjectReference?.toUi()
            val duplicate = it.duplicate?.subjectReference?.toUi()
            val isCanonical = canonical?.number == number && !it.isCrossRepository
            val other = if (isCanonical) duplicate else canonical
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Duplicate16, subjects = listOfNotNull(other)) {
                text(if (isCanonical) "marked another ${other.noun} as a duplicate of this one" else "marked this as a duplicate")
            }
        }
        onUnmarkedAsDuplicateEvent?.let {
            val canonical = it.canonical?.subjectReference?.toUi()
            val duplicate = it.duplicate?.subjectReference?.toUi()
            val isCanonical = canonical?.number == number && !it.isCrossRepository
            val other = if (isCanonical) duplicate else canonical
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Duplicate16, subjects = listOfNotNull(other)) {
                text(if (isCanonical) "unmarked another ${other.noun} as a duplicate of this one" else "marked this as not a duplicate")
            }
        }
        onSubIssueAddedEvent?.let {
            return relation(source(it.createdAt, it.actor?.actorFields), "added a sub-issue", it.subIssue?.issueReference?.toUi())
        }
        onSubIssueRemovedEvent?.let {
            return relation(source(it.createdAt, it.actor?.actorFields), "removed a sub-issue", it.subIssue?.issueReference?.toUi())
        }
        onParentIssueAddedEvent?.let {
            return relation(source(it.createdAt, it.actor?.actorFields), "added a parent issue", it.parent?.issueReference?.toUi())
        }
        onParentIssueRemovedEvent?.let {
            return relation(source(it.createdAt, it.actor?.actorFields), "removed a parent issue", it.parent?.issueReference?.toUi())
        }
        onBlockedByAddedEvent?.let {
            return blocking(
                source(it.createdAt, it.actor?.actorFields),
                "marked $thisSubject as blocked by",
                it.blockingIssue?.issueReference?.toUi(),
            )
        }
        onBlockedByRemovedEvent?.let {
            return blocking(
                source(it.createdAt, it.actor?.actorFields),
                "marked $thisSubject as no longer blocked by",
                it.blockingIssue?.issueReference?.toUi(),
            )
        }
        onBlockingAddedEvent?.let {
            return blocking(
                source(it.createdAt, it.actor?.actorFields),
                "marked $thisSubject as blocking",
                it.blockedIssue?.issueReference?.toUi(),
            )
        }
        onBlockingRemovedEvent?.let {
            return blocking(
                source(it.createdAt, it.actor?.actorFields),
                "marked $thisSubject as no longer blocking",
                it.blockedIssue?.issueReference?.toUi(),
            )
        }
        return null
    }

    private fun relation(source: EventSource, text: String, subject: LinkedSubject?) =
        source.entry(Octicons.IssueTracks16, subjects = listOfNotNull(subject)) { text(text) }

    private fun blocking(source: EventSource, text: String, subject: LinkedSubject?) =
        source.entry(Octicons.Blocked16, subjects = listOfNotNull(subject)) { text(if (subject == null) "$text another issue" else text) }

    private fun TimelineItem.projectEvent(): TimelineEntry? {
        onAddedToProjectV2Event?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Table16) {
                text("added this to "); project(it.project?.title, it.project?.url)
            }
        }
        onRemovedFromProjectV2Event?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Table16) {
                text("removed this from "); project(it.project?.title, it.project?.url)
            }
        }
        onConvertedFromDraftEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.IssueDraft16) {
                text("converted this from a draft issue in "); project(it.project?.title, it.project?.url)
            }
        }
        onProjectV2ItemStatusChangedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Table16) {
                text("moved this")
                if (it.previousStatus.isNotEmpty()) { text(" from "); strong(it.previousStatus) }
                if (it.status.isNotEmpty()) { text(" to "); strong(it.status) }
                text(" in "); project(it.project?.title, it.project?.url)
            }
        }
        onAddedToProjectEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Project16) { text("added this to a classic project") }
        }
        onMovedColumnsInProjectEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Project16) { text("moved this in a classic project") }
        }
        onRemovedFromProjectEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Project16) { text("removed this from a classic project") }
        }
        onConvertedNoteToIssueEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.IssueOpened16) {
                text("created this issue from a note in a classic project")
            }
        }
        return null
    }

    private fun EventTextBuilder.project(title: String?, url: String?) =
        if (title != null && url != null) link(title, url) else text("a private project")

    private fun TimelineItem.branchEvent(): TimelineEntry? {
        onHeadRefForcePushedEvent?.let {
            val branch = it.ref?.name ?: it.pullRequest.headRefName
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.RepoPush16) {
                text("force-pushed the "); branch(branch); text(" branch")
                it.beforeCommit?.let { commit -> text(" from "); code(commit.abbreviatedOid, commit.url) }
                it.afterCommit?.let { commit -> text(" to "); code(commit.abbreviatedOid, commit.url) }
            }
        }
        onBaseRefForcePushedEvent?.let {
            val branch = it.ref?.name ?: it.pullRequest.baseRefName
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.RepoPush16) {
                text("force-pushed the "); branch(branch); text(" branch")
                it.beforeCommit?.let { commit -> text(" from "); code(commit.abbreviatedOid, commit.url) }
                it.afterCommit?.let { commit -> text(" to "); code(commit.abbreviatedOid, commit.url) }
            }
        }
        onHeadRefDeletedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitBranch16) {
                text("deleted the "); branch(it.headRefName); text(" branch")
            }
        }
        onHeadRefRestoredEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitBranch16) {
                text("restored the "); branch(it.pullRequest.headRefName); text(" branch")
            }
        }
        onBaseRefChangedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitBranch16) {
                text("changed the base branch from "); branch(it.previousRefName); text(" to "); branch(it.currentRefName)
            }
        }
        onBaseRefDeletedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitBranch16) {
                text("deleted the base branch"); it.baseRefName?.let { name -> text(" "); branch(name) }
            }
        }
        onAutomaticBaseChangeSucceededEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitBranch16) {
                text("automatically changed the base branch from "); branch(it.oldBase); text(" to "); branch(it.newBase)
            }
        }
        onAutomaticBaseChangeFailedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.Alert16) {
                text("couldn't automatically change the base branch from "); branch(it.oldBase); text(" to "); branch(it.newBase)
            }
        }
        onAddedToStackEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.StackAdd16) {
                text("added this pull request to a stack"); it.stackNumber?.let { stack -> text(" "); strong("#$stack") }
            }
        }
        onRemovedFromStackEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.StackRemove16) {
                text("removed this pull request from a stack"); it.stackNumber?.let { stack -> text(" "); strong("#$stack") }
            }
        }
        return null
    }

    /** Merging, the merge queue, reviews that were dismissed, and deployments. */
    private fun TimelineItem.mergeEvent(): TimelineEntry? {
        onMergedEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMerge16, EventTone.Done) {
                text("merged")
                it.commit?.commitReference?.let { commit -> text(" commit "); code(commit.abbreviatedOid, commit.url) }
                text(" into "); branch(it.mergeRefName)
            }
        }
        onReviewDismissedEvent?.let {
            val commit = it.pullRequestCommit?.commit?.commitReference
            return source(it.createdAt, it.actor?.actorFields).entry(
                Octicons.X16,
                messageHtml = it.dismissalMessageHTML?.ifBlank { null },
            ) {
                text("dismissed "); actor(it.review?.author?.actorFields?.toUi() ?: ActorUi.Ghost); text("’s stale review")
                if (commit != null) { text(" via "); code(commit.abbreviatedOid, commit.url) }
            }
        }
        onAutoMergeEnabledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMerge16) { text("enabled auto-merge") }
        }
        onAutoSquashEnabledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMerge16) { text("enabled auto-merge (squash)") }
        }
        onAutoRebaseEnabledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMerge16) { text("enabled auto-merge (rebase)") }
        }
        onAutoMergeDisabledEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMerge16) {
                text("disabled auto-merge"); it.reason?.ifBlank { null }?.let { reason -> text(": $reason") }
            }
        }
        onAddedToMergeQueueEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMergeQueue16) {
                text("added this pull request to the ")
                it.mergeQueue?.let { queue -> link("merge queue", queue.url) } ?: text("merge queue")
            }
        }
        onRemovedFromMergeQueueEvent?.let {
            return source(it.createdAt, it.actor?.actorFields).entry(Octicons.GitMergeQueue16) {
                text("removed this pull request from the ")
                it.mergeQueue?.let { queue -> link("merge queue", queue.url) } ?: text("merge queue")
                it.reason?.ifBlank { null }?.let { reason -> text(" ($reason)") }
            }
        }
        onDeployedEvent?.let {
            val status = it.deployment.latestStatus
            return source(it.createdAt, it.actor?.actorFields)
                .deployment(status?.state, it.deployment.environment ?: status?.environment, status?.environmentUrl)
        }
        onDeploymentEnvironmentChangedEvent?.let {
            val status = it.deploymentStatus
            return source(it.createdAt, it.actor?.actorFields).deployment(status.state, status.environment, status.environmentUrl)
        }
        return null
    }

    private fun TimelineItem.source(createdAt: Instant, actor: ActorFields?) =
        EventSource(id, createdAt, actor)
}

private fun fieldValue(value: String?, options: List<IssueFieldOption>?): String =
    options.orEmpty().joinToString { it.name }.ifEmpty { value }.orEmpty().ifEmpty { "nothing" }

private val LinkedSubject?.noun: String get() = if (this?.isPullRequest == true) "pull request" else "issue"

private val LockReason.title: String?
    get() = when (this) {
        LockReason.OFF_TOPIC -> "off-topic"
        LockReason.TOO_HEATED -> "too heated"
        LockReason.RESOLVED -> "resolved"
        LockReason.SPAM -> "spam"
        else -> null
    }

private val UserBlockDuration.suffix: String
    get() = when (this) {
        UserBlockDuration.ONE_DAY -> " for 1 day"
        UserBlockDuration.THREE_DAYS -> " for 3 days"
        UserBlockDuration.ONE_WEEK -> " for 1 week"
        UserBlockDuration.ONE_MONTH -> " for 1 month"
        else -> ""
    }
