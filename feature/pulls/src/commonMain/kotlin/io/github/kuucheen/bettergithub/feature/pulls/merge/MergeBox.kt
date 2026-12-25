package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.feature.pulls.checks.Check
import io.github.kuucheen.bettergithub.feature.pulls.checks.summary
import io.github.kuucheen.bettergithub.feature.pulls.checks.withExpected

enum class MergeTone { Success, Pending, Blocking, Neutral }

/** What a section is about, which decides about the content and buttons below its text. */
enum class MergeTopic { Queue, AutoMerge, Reviews, Conversations, Checks, Conflicts, Outdated, Mergeability, Requirements, Draft }

/** One line of the merge box: an icon, a title and what it means. */
@Immutable
data class MergeSection(val topic: MergeTopic, val tone: MergeTone, val title: String, val description: String)

/** The main button of the merge box. */
sealed interface MergeAction {
    data object Merge : MergeAction
    data object EnableAutoMerge : MergeAction
    data object DisableAutoMerge : MergeAction

    /** Puts the pull request into the queue, now or once everything is ready. */
    data object MergeWhenReady : MergeAction
    data object LeaveQueue : MergeAction
    data object ReadyForReview : MergeAction

    /** Merging is up to the user but not possible right now. */
    data object Blocked : MergeAction
}

@Immutable
data class MergeBox(
    val sections: List<MergeSection>,
    /** Null for people who may not merge. */
    val action: MergeAction?,
    /** Offers admins to merge although requirements are missing. */
    val canBypass: Boolean,
) {
    val tone: MergeTone
        get() = when {
            sections.any { it.tone == MergeTone.Blocking } -> MergeTone.Blocking
            sections.any { it.tone == MergeTone.Pending } -> MergeTone.Pending
            sections.any { it.topic == MergeTopic.Draft } -> MergeTone.Neutral
            else -> MergeTone.Success
        }
}

/** The whole box in a title and a description, for places without room for the sections. */
data class MergeHeadline(val tone: MergeTone, val title: String, val description: String)

fun MergeBox.headline(): MergeHeadline {
    val open = sections.filter { it.tone == MergeTone.Blocking || it.tone == MergeTone.Pending }
    val title = when {
        tone == MergeTone.Blocking -> "Merging is blocked"
        tone == MergeTone.Pending -> "Not ready to merge yet"
        sections.any { it.topic == MergeTopic.Draft } -> "Still a work in progress"
        else -> "Ready to merge"
    }
    val details = open.ifEmpty { sections.filter { it.topic != MergeTopic.Draft } }.map { it.title }
    // A section may already say the same as the title.
    return MergeHeadline(tone, title, details.filter { it != title }.ifEmpty { open.map { it.description } }.joinToString(" · "))
}

private val READY = setOf(MergeStateStatus.CLEAN, MergeStateStatus.HAS_HOOKS, MergeStateStatus.UNSTABLE)

/** Decides what the merge box of an open pull request says. [checks] is null while they are loading. */
fun MergeStatus.mergeBox(checks: List<Check>?): MergeBox {
    val requirements = listOfNotNull(
        reviewSection(),
        conversationSection(),
        checks?.withExpected(rules.checks)?.let(::checkSection),
    )
    val branch = branchSection(explained = requirements.any { it.tone != MergeTone.Success && it.tone != MergeTone.Neutral })
    return MergeBox(
        sections = listOfNotNull(queueSection(), autoMergeSection()) + requirements + listOfNotNull(branch, draftSection()),
        action = mergeAction(),
        canBypass = permissions.canBypass && state == SubjectState.PullOpen && mergeState !in READY &&
            mergeable == MergeableState.MERGEABLE && autoMerge == null,
    )
}

private fun MergeStatus.mergeAction(): MergeAction? = when {
    state == SubjectState.PullDraft -> MergeAction.ReadyForReview.takeIf { permissions.canUpdate }
    queue?.position != null -> MergeAction.LeaveQueue.takeIf { permissions.canMerge }
    autoMerge != null -> MergeAction.DisableAutoMerge.takeIf { permissions.canDisableAutoMerge }
    !permissions.canMerge -> MergeAction.EnableAutoMerge.takeIf { permissions.canEnableAutoMerge }
    mergeable == MergeableState.CONFLICTING -> MergeAction.Blocked
    queue != null -> MergeAction.MergeWhenReady
    mergeState in READY -> MergeAction.Merge
    permissions.canEnableAutoMerge -> MergeAction.EnableAutoMerge
    else -> MergeAction.Blocked
}

private fun MergeStatus.queueSection(): MergeSection? {
    val position = queue?.position ?: return null
    val time = queue.secondsToMerge?.let { " It should be merged in about ${plural((it / 60).coerceAtLeast(1), "minute")}." }
    return MergeSection(
        MergeTopic.Queue,
        MergeTone.Pending,
        "Queued to merge into $baseBranch",
        "This pull request is #$position in the merge queue.${time.orEmpty()}",
    )
}

private fun MergeStatus.autoMergeSection(): MergeSection? = autoMerge?.let {
    val by = it.enabledBy?.let { login -> " $login enabled this." }.orEmpty()
    val outcome = if (queue != null) "be added to the merge queue" else "be merged"
    MergeSection(
        MergeTopic.AutoMerge,
        MergeTone.Neutral,
        "Auto-merge enabled",
        "This pull request will $outcome automatically when all requirements are met.$by",
    )
}

private fun MergeStatus.reviewSection(): MergeSection? {
    fun section(tone: MergeTone, title: String, description: String) = MergeSection(MergeTopic.Reviews, tone, title, description)
    val approvals = reviews.approvedBy.size
    val objections = reviews.changesRequestedBy.size
    return when {
        reviews.decision == PullRequestReviewDecision.CHANGES_REQUESTED || (reviews.decision == null && objections > 0) -> section(
            if (reviews.decision == null) MergeTone.Neutral else MergeTone.Blocking,
            "Changes requested",
            "${plural(objections.coerceAtLeast(1), "review")} requesting changes by reviewers with write access.",
        )
        reviews.decision == PullRequestReviewDecision.REVIEW_REQUIRED -> section(
            MergeTone.Blocking,
            "Review required",
            requiredReviewText(approvals),
        )
        approvals > 0 -> section(
            MergeTone.Success,
            "Changes approved",
            "${plural(approvals, "approving review")} by reviewers with write access.",
        )
        reviews.awaiting.isNotEmpty() ->
            section(MergeTone.Neutral, "Review requested", "Review has been requested on this pull request. It is not required to merge.")
        else -> null
    }
}

private fun MergeStatus.requiredReviewText(approvals: Int): String {
    val missingOwners = rules.codeOwners && (reviews.awaitingCodeOwners.isNotEmpty() || approvals >= rules.approvals)
    return when {
        missingOwners && reviews.awaitingCodeOwners
            .isNotEmpty() -> "Code owner review required by ${reviews.awaitingCodeOwners.joinToString(", ")}."
        missingOwners -> "Code owner review required by reviewers with write access."
        rules.lastPushApproval && approvals >= rules.approvals -> "New changes require approval from someone other than the last pusher."
        rules.approvals > 1 -> {
            val soFar = if (approvals > 0) " So far there ${if (approvals == 1) "is" else "are"} $approvals." else ""
            "At least ${rules.approvals} approving reviews are required by reviewers with write access.$soFar"
        }
        else -> "At least 1 approving review is required by reviewers with write access."
    }
}

private fun MergeStatus.conversationSection(): MergeSection? {
    if (!rules.resolvedConversations || unresolvedConversations == 0) return null
    val subject = if (unresolvedConversations == 1) "1 conversation" else "$unresolvedConversations conversations"
    return MergeSection(
        MergeTopic.Conversations,
        MergeTone.Blocking,
        "Unresolved conversations",
        "$subject must be resolved before merging.",
    )
}

private fun checkSection(checks: List<Check>): MergeSection? = checks.summary()?.let {
    val tone = when (it.state) {
        CheckState.Failure -> MergeTone.Blocking
        CheckState.Pending -> MergeTone.Pending
        else -> MergeTone.Success
    }
    MergeSection(MergeTopic.Checks, tone, it.title, it.description)
}

/** [explained] tells whether another section already says why merging is blocked. */
private fun MergeStatus.branchSection(explained: Boolean): MergeSection? = when {
    queue?.position != null -> null
    mergeable == MergeableState.CONFLICTING -> MergeSection(
        MergeTopic.Conflicts,
        MergeTone.Blocking,
        "This branch has conflicts that must be resolved",
        if (head.canPush) {
            "Resolve them on github.com or with the command line before continuing."
        } else {
            "Only those with write access to this repository can resolve them."
        },
    )
    mergeable != MergeableState.MERGEABLE -> MergeSection(
        MergeTopic.Mergeability,
        MergeTone.Pending,
        "Checking for the ability to merge automatically…",
        "Hang in there while we check the branch's status.",
    )
    mergeState == MergeStateStatus.BEHIND || permissions.canUpdateBranch -> MergeSection(
        MergeTopic.Outdated,
        if (mergeState == MergeStateStatus.BEHIND) MergeTone.Blocking else MergeTone.Neutral,
        "This branch is out-of-date with the base branch",
        "Merge the latest changes from $baseBranch into this branch.",
    )
    mergeState == MergeStateStatus.BLOCKED && !explained && state != SubjectState.PullDraft && queue == null ->
        MergeSection(MergeTopic.Requirements, MergeTone.Blocking, "Merging is blocked", otherRequirements())
    else -> MergeSection(
        MergeTopic.Mergeability,
        MergeTone.Success,
        "No conflicts with base branch",
        "Merging can be performed automatically.",
    )
}

/** GitHub doesn't tell which rule blocks, so this names the ones that can't be checked from here. */
private fun MergeStatus.otherRequirements(): String {
    val rules = listOfNotNull(
        "commits must have verified signatures".takeIf { rules.signedCommits },
        "the history must be linear".takeIf { rules.linearHistory },
        "it must be deployed to ${rules.deployments.joinToString(", ")}".takeIf { rules.deployments.isNotEmpty() },
    )
    if (rules.isEmpty()) return "The rules of $baseBranch don't allow this merge."
    return "The rules of $baseBranch require that ${rules.joinToString(" and ")}."
}

private fun MergeStatus.draftSection(): MergeSection? =
    if (state != SubjectState.PullDraft) {
        null
    } else {
        MergeSection(
            MergeTopic.Draft,
            MergeTone.Neutral,
            "This pull request is still a work in progress",
            "Draft pull requests cannot be merged.",
        )
    }

val PullRequestMergeMethod.title: String
    get() = when (this) {
        PullRequestMergeMethod.SQUASH -> "Squash and merge"
        PullRequestMergeMethod.REBASE -> "Rebase and merge"
        else -> "Create a merge commit"
    }

/** The text of the button, which is shorter than the [title] for merge commits. */
val PullRequestMergeMethod.buttonText: String
    get() = if (this == PullRequestMergeMethod.MERGE) "Merge pull request" else title

val PullRequestMergeMethod.description: String
    get() = when (this) {
        PullRequestMergeMethod.SQUASH -> "All commits from this branch will be combined into one commit in the base branch."
        PullRequestMergeMethod.REBASE -> "All commits from this branch will be rebased and added to the base branch."
        else -> "All commits from this branch will be added to the base branch via a merge commit."
    }
