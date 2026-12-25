package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.feature.projects.filter.ProjectFilter
import io.github.kuucheen.bettergithub.feature.projects.filter.completeFilter
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class ProjectFilterTest {
    private val crash = item(
        "crash",
        "Crash when opening a board",
        "doing",
        5.0,
        LocalDate(2026, 3, 20),
        sprint = "s2",
        labels = listOf("bug"),
        assignees = listOf("mona"),
    )
    private val docs = item(
        "docs", "Write docs", "todo", 1.0, LocalDate(2026, 4, 2), sprint = "s3", labels = listOf("docs", "good first issue"),
    )
    private val done = item("done", "Dark mode", "done", 3.0, sprint = "s1", assignees = listOf("hubot"), state = SubjectState.IssueClosed)
    private val draft = item("draft", "An idea", kind = ItemKind.Draft, state = SubjectState.IssueDraft)
    private val pull = item("pull", "Fix crash", kind = ItemKind.Pull, state = SubjectState.PullMerged)
    private val all = listOf(crash, docs, done, draft, pull)

    private fun find(filter: String): List<String> {
        val matcher = ProjectFilter(filter, sampleFields, viewer = "mona", sampleToday)
        return all.filter(matcher::matches).map { it.id }
    }

    @Test
    fun optionsMatchAnyOfSeveralValues() {
        assertEquals(listOf("crash"), find("status:\"In progress\""))
        assertEquals(listOf("crash", "docs"), find("status:\"in progress\",Todo"))
        assertEquals(listOf("docs", "done", "draft", "pull"), find("-status:\"In progress\""))
        assertEquals(listOf("done"), find("status:Do*"))
    }

    @Test
    fun peopleAndLabels() {
        assertEquals(listOf("crash"), find("assignee:@me"))
        assertEquals(listOf("crash", "done"), find("assignee:mona,hubot"))
        assertEquals(listOf("docs"), find("label:\"good first issue\""))
        assertEquals(listOf("docs", "done", "draft", "pull"), find("-label:bug"))
    }

    @Test
    fun missingValues() {
        assertEquals(listOf("docs", "draft", "pull"), find("no:assignee"))
        assertEquals(listOf("crash", "done"), find("-no:assignee"))
        assertEquals(listOf("crash", "docs", "done"), find("has:story-points"))
    }

    @Test
    fun kindsAndStates() {
        assertEquals(listOf("crash", "docs", "draft"), find("is:open"))
        assertEquals(listOf("done", "pull"), find("is:closed"))
        assertEquals(listOf("pull"), find("is:pr is:merged"))
        assertEquals(listOf("crash", "docs", "done", "draft"), find("is:issue"))
    }

    @Test
    fun numbersAndDates() {
        assertEquals(listOf("crash", "done"), find("story-points:>=3"))
        assertEquals(listOf("docs", "done"), find("story-points:1..3"))
        assertEquals(listOf("crash"), find("due-date:<=@today+7d"))
        assertEquals(listOf("docs"), find("due-date:2026-04-01..*"))
        assertEquals(emptyList(), find("story-points:>many"))
    }

    @Test
    fun iterations() {
        assertEquals(listOf("crash"), find("sprint:@current"))
        assertEquals(listOf("docs"), find("sprint:@next"))
        assertEquals(listOf("done"), find("sprint:@previous"))
        assertEquals(listOf("crash", "docs"), find("sprint:>=@current"))
        assertEquals(listOf("docs"), find("sprint:\"Sprint 3\""))
    }

    @Test
    fun freeText() {
        assertEquals(listOf("crash", "pull"), find("crash"))
        assertEquals(listOf("pull"), find("-status:* crash is:pr"))
        assertEquals(emptyList(), find("rash"))
        assertEquals(all.map { it.id }, find("status:"))
    }

    @Test
    fun namesOfUnknownFieldsAreReported() {
        val filter = ProjectFilter("team:mobile no:owner is:open", sampleFields, null, sampleToday)
        assertEquals(listOf("team", "owner"), filter.unknownNames)
    }

    @Test
    fun newItemsGetWhatTheFilterAsksFor() {
        val filter = ProjectFilter("status:Todo sprint:@current story-points:>3 -status:Done", sampleFields, null, sampleToday)
        assertEquals(mapOf(statusField to FieldValue.Options("todo"), sprintField to FieldValue.InIteration("s2")), filter.impliedValues())
    }

    @Test
    fun completionReplacesTheLastWord() {
        fun complete(filter: String) = completeFilter(filter, sampleFields, all)
        assertEquals("is:open status:", complete("is:open sta").first().filter)
        assertEquals("-label:", complete("-lab").single().filter)
        assertEquals(listOf("Todo", "In progress", "Done"), complete("status:").map { it.text })
        assertEquals("status:Todo,\"In progress\" ", complete("status:Todo,in").single().filter)
        assertEquals("status:\"In progress\" ", complete("status:\"In pro").single().filter)
        assertEquals(listOf("@current", "@next", "@previous"), complete("sprint:@").map { it.text })
    }
}
