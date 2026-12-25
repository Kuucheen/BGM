package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.CommentAuthorAssociation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class TimelineGroupingTest {
    private val start = Instant.parse("2026-01-01T12:00:00Z")
    private val mona = actor("mona")
    private val hubot = actor("hubot")

    private fun actor(login: String) = ActorUi(login, login, null, null, "")
    private fun label(name: String) = LabelUi(name, name, "ededed")
    private fun added(name: String, minute: Int, by: ActorUi = mona) =
        TimelineEntry.Event("$name$minute", start + minute.minutes, by, TimelineChange.Labels(listOf(label(name)), emptyList()))

    private fun commit(oid: String, author: ActorUi? = mona) = CommitUi(oid, "", oid, start, author, null, null)
    private fun List<EventText>.plain() = joinToString("") {
        when (it) {
            is EventText.Plain -> it.text
            is EventText.Strong -> it.text
            is EventText.Actor -> "@${it.actor.login}"
            is EventText.Label -> "[${it.name}]"
            is EventText.Code -> it.text
            is EventText.Link -> it.text
            is EventText.Branch -> it.name
            is EventText.Struck -> it.text
        }
    }

    @Test
    fun combinesLabelChangesOfOnePerson() {
        val removed = TimelineEntry.Event("r", start + 3.minutes, mona, TimelineChange.Labels(emptyList(), listOf(label("triage"))))
        val group = listOf(added("bug", 0), added("cli", 1), removed).grouped().single() as TimelineEntry.Event
        assertEquals("added [bug] [cli] and removed [triage] labels", group.sentence().plain())
        assertEquals("bug0", group.id)
    }

    @Test
    fun keepsOtherPeopleAndLaterChangesApart() {
        assertEquals(2, listOf(added("bug", 0), added("cli", 1, by = hubot)).grouped().size)
        assertEquals(2, listOf(added("bug", 0), added("cli", 2.hours.inWholeMinutes.toInt())).grouped().size)
    }

    @Test
    fun doesNotCombineDifferentKinds() {
        val pinned = TimelineEntry.Event("p", start, mona, TimelineChange.Other(Octicons.Pin16, listOf(EventText.Plain("pinned this"))))
        assertEquals(4, listOf(added("bug", 0), pinned, pinned.copy(id = "q"), added("cli", 1)).grouped().size)
    }

    @Test
    fun doesNotMentionThatMergingClosedThePullRequest() {
        val merged = TimelineEntry.Event(
            "m", start, mona, TimelineChange.Other(Octicons.GitMerge16, listOf(EventText.Plain("merged")), EventTone.Done),
        )
        val closed = TimelineEntry.Event(
            "c", start, mona, TimelineChange.Other(Octicons.GitPullRequestClosed16, listOf(EventText.Plain("closed this"))),
        )
        assertEquals(listOf(merged), listOf(merged, closed).grouped())
        assertEquals(listOf(closed, merged), listOf(closed, merged).grouped())
    }

    @Test
    fun combinesCommits() {
        val pushes = listOf("a", "b", "c").map { TimelineEntry.Commits(it, start, listOf(commit(it))) }
        val commits = pushes.grouped().single() as TimelineEntry.Commits
        assertEquals(listOf("a", "b", "c"), commits.commits.map { it.oid })
        assertEquals(mona, commits.commits.singleAuthor())
        assertEquals(null, listOf(commit("a"), commit("b", hubot)).singleAuthor())
    }

    @Test
    fun describesAssignments() {
        fun sentence(added: List<ActorUi>, removed: List<ActorUi>) =
            TimelineEntry.Event("a", start, mona, TimelineChange.Assignees(added, removed)).sentence().plain()
        assertEquals("self-assigned this", sentence(listOf(mona), emptyList()))
        assertEquals("assigned @hubot and unassigned @x", sentence(listOf(hubot), listOf(actor("x"))))
        assertEquals("assigned @hubot, @x and @y", sentence(listOf(hubot, actor("x"), actor("y")), emptyList()))
        assertEquals("removed their assignment", sentence(emptyList(), listOf(mona)))
    }

    @Test
    fun changesAndRemovesComments() {
        val comment = CommentUi("c", CommentKind.IssueComment, mona, CommentAuthorAssociation.NONE, "a", "a", start, "")
        val entries = listOf(added("bug", 0), TimelineEntry.Comment(comment))
        assertEquals("b", (entries.changeComment("c") { it.copy(body = "b") }[1] as TimelineEntry.Comment).comment.body)
        assertEquals(1, entries.changeComment("c") { null }.size)
    }
}
