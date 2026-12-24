package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionCount
import kotlin.time.Instant

/** One of everything the timeline can show, including what the account behind the proxy can't see on public repositories. */
internal object Fixtures {
    val repo = RepoId("octo-org", "octo-repo")
    private val time = Instant.parse("2026-03-01T12:00:00Z")
    private val mona = ActorUi("U_1", "octocat", "Mona", "https://avatars.githubusercontent.com/u/583231?v=4", "https://github.com/octocat")
    private val longName = mona.copy(id = "U_2", login = "somebody-with-a-really-long-user-name-39")

    private fun comment(id: String, author: ActorUi, html: String) =
        CommentUi(
            id,
            CommentKind.IssueComment,
            author,
            CommentAuthorAssociation.NONE,
            html,
            html,
            time,
            "https://github.com/$repo/issues/1#$id",
        )

    val ownComment = comment("own", mona, "<p>I'll look into this.</p>").copy(
        association = CommentAuthorAssociation.MEMBER,
        reactions = listOf(ReactionCount(Reaction.ThumbsUp, 3, true), ReactionCount(Reaction.Eyes, 1, false)),
        editedAt = time,
        viewerDidAuthor = true,
        viewerCanReact = true,
        viewerCanUpdate = true,
        viewerCanDelete = true,
        viewerCanMinimize = true,
    )

    private val linked = LinkedSubject(
        "PR_1",
        repo,
        12,
        "Handle empty responses without crashing",
        "",
        SubjectState.PullMerged,
        isPullRequest = true,
    )
    private val foreign = linked.copy(
        id = "I_1",
        repo = RepoId("octo-org", "another-repo"),
        number = 7,
        state = SubjectState.IssueOpen,
        isPullRequest = false,
    )

    private fun commit(oid: String, headline: String, checks: CheckState?) = CommitUi(oid, "", headline, time, mona, null, null, checks)

    private fun event(id: String, change: TimelineChange, actor: ActorUi = mona) = TimelineEntry.Event(id, time, actor, change)

    val timeline: List<TimelineEntry> = listOf(
        TimelineEntry.Comment(ownComment),
        event(
            "labels",
            TimelineChange.Labels(
                added = listOf(LabelUi("1", "bug", "d73a4a"), LabelUi("2", "good first issue", "7057ff")),
                removed = listOf(LabelUi("3", "needs-triage", "fbca04")),
            ),
        ),
        TimelineEntry.Comment(comment("hidden", longName, "<p>Spam</p>").copy(minimizedReason = "off-topic")),
        event("mentions", TimelineChange.Mentions(listOf(linked, foreign)), longName),
        TimelineEntry.Commits(
            "commits",
            time,
            listOf(
                commit("1234567890", "Retry requests that time out", CheckState.Failure),
                commit("abcdef1234", "Explain in the documentation why requests are retried and how often", CheckState.Success),
            ),
        ),
        TimelineEntry.Review(comment("r1", longName, ""), PullRequestReviewState.CHANGES_REQUESTED, time, 2, null, listOf("core")),
        TimelineEntry.Review(comment("r2", mona, ""), PullRequestReviewState.APPROVED, time, 0, null, authorHasWriteAccess = true),
        TimelineEntry.NewChanges("new", time, "1234567890"),
        event("merged", TimelineChange.Other(Octicons.GitMerge16, eventText { text("merged into "); branch("main") }, EventTone.Done)),
        event(
            "closed",
            TimelineChange.Other(Octicons.Skip16, eventText { text("closed this as "); strong("not planned") }, EventTone.Neutral),
        ),
        TimelineEntry.Comment(comment("long", longName, "<p>Thanks!</p>").copy(association = CommentAuthorAssociation.CONTRIBUTOR)),
    )
}
