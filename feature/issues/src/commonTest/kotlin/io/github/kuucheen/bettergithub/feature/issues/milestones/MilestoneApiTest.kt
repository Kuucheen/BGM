package io.github.kuucheen.bettergithub.feature.issues.milestones

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.issues.FakeGitHub
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class MilestoneApiTest {
    private val github = FakeGitHub("""{"number": 7}""")
    private val api = MilestoneApi(RepoId("octo", "app"), github.client)

    @Test
    fun createsWithADueDate() = runTest {
        assertEquals(7, api.create(MilestoneInput("v1", "First", LocalDate(2026, 3, 5))))
        assertEquals("""POST /repos/octo/app/milestones {"title":"v1","description":"First","due_on":"2026-03-05T12:00:00Z"}""", github.requests.single())
    }

    @Test
    fun removesTheDueDateWithNull() = runTest {
        api.edit(7, MilestoneInput("v1", "", null))
        assertEquals("""PATCH /repos/octo/app/milestones/7 {"title":"v1","description":"","due_on":null}""", github.requests.single())
    }

    @Test
    fun closesAndDeletes() = runTest {
        api.setClosed(7, true)
        api.delete(7)
        assertEquals(listOf("""PATCH /repos/octo/app/milestones/7 {"state":"closed"}""", "DELETE /repos/octo/app/milestones/7"), github.requests)
    }
}
