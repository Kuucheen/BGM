package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.api.fieldInput
import io.github.kuucheen.bettergithub.feature.projects.item.contentQuery
import io.github.kuucheen.bettergithub.feature.projects.item.isGitHubLink
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner
import io.github.kuucheen.bettergithub.feature.projects.project.updateInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

class ItemApiTest {
    private val github = FakeGitHub()
    private val api = ItemApi(github.client)

    /** The variables of the only request that [change] sends. */
    private fun variablesOf(change: suspend () -> Unit): String = runBlocking {
        change()
        github.requests.single().substringAfter("\"variables\":").substringBefore(",\"query\"")
    }

    @Test
    fun valuesAreSentByType() {
        assertEquals(
            """{"projectId":"p","itemId":"a","fieldId":"status","value":{"singleSelectOptionId":"done"}}""",
            variablesOf { api.setValue("p", item("a"), statusField, FieldValue.Options("done")) },
        )
    }

    @Test
    fun dates() = assertEquals(
        """{"projectId":"p","itemId":"a","fieldId":"due","value":{"date":"2026-03-05"}}""",
        variablesOf { api.setValue("p", item("a"), dueField, FieldValue.Date(LocalDate(2026, 3, 5))) },
    )

    @Test
    fun multiSelectFieldsTakeAList() {
        val field = statusField.copy(type = FieldType.MULTI_SELECT)
        assertEquals(listOf("todo"), fieldInput(field, FieldValue.Options("todo")).multiSelectOptionIds.getOrNull())
    }

    @Test
    fun emptyValuesAreCleared() {
        assertEquals("""{"projectId":"p","itemId":"a","fieldId":"due"}""", variablesOf { api.setValue("p", item("a"), dueField, null) })
        assertTrue("clearProjectV2ItemFieldValue" in github.requests.single())
    }

    @Test
    fun fieldsOfTheOrganizationAreSetOnTheIssue() {
        val field = statusField.copy(issueFieldId = "org-status")
        assertEquals(
            """{"issueId":"content-a","field":{"fieldId":"org-status","singleSelectOptionId":"todo"}}""",
            variablesOf { api.setValue("p", item("a"), field, FieldValue.Options("todo")) },
        )
    }

    @Test
    fun existingOptionsKeepTheirIds() {
        val input = updateInput(statusField.copy(options = statusField.options.take(1) + FieldOption("", "New")))
        val options = input.singleSelectOptions.getOrNull().orEmpty()
        assertEquals(listOf("todo", null), options.map { it.id.getOrNull() })
        assertEquals(listOf("Todo", "New"), options.map { it.name })
        assertNull(input.multiSelectOptions.getOrNull())
    }

    @Test
    fun linksAndNumbersFindContent() {
        assertTrue(isGitHubLink("https://github.com/octo/app/issues/12#issuecomment-1"))
        assertFalse(isGitHubLink("see https://github.com/octo/app"))
        val owner = ProjectOwner("o", "octo", isOrg = true)
        assertEquals("org:octo sort:updated-desc is:open", contentQuery("", emptyList(), owner))
        assertEquals("repo:octo/app sort:updated-desc 12", contentQuery("#12", listOf(LinkedRepo("r", RepoId("octo", "app"))), owner))
    }
}
