package io.github.kuucheen.bettergithub.feature.issues.create

import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.issues.FakeGitHub
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class NewIssueApiTest {
    private val repo = RepoId("octo", "app")
    private val template = IssueTemplate.Markdown(
        "bug.md", "Bug", "", "", "", listOf(LabelUi("L1", "bug", "ff0000")), emptyList(), type = null,
    )

    private fun options(canTriage: Boolean) =
        NewIssueOptions("R1", listOf(template), emptyList(), allowsBlank = true, canCreate = true, canTriage = canTriage)

    private suspend fun inputFor(canTriage: Boolean): String {
        // The answer has no issue, which is fine because only the request matters here.
        val github = FakeGitHub("""{"data":{"createIssue":null}}""")
        val issue = NewIssue(" Crash ", "It broke", template, IssueExtras(labels = template.labels))
        assertFailsWith<GitHubException> { NewIssueApi(repo, github.client).create(options(canTriage), issue) }
        return github.requests.single().substringAfter("\"input\":").substringBefore("}")
    }

    @Test
    fun maintainersSetLabelsThemselves() = runTest {
        assertEquals("""{"body":"It broke","labelIds":["L1"],"repositoryId":"R1","title":"Crash"""", inputFor(canTriage = true))
    }

    @Test
    fun othersLeaveThatToTheTemplate() = runTest {
        assertEquals("""{"body":"It broke","issueTemplate":"Bug","repositoryId":"R1","title":"Crash"""", inputFor(canTriage = false))
    }

    @Test
    fun rendersAllTextsAtOnce() = runTest {
        val github = FakeGitHub("<p>One</p>\n<p>bettergithub-next-text</p>\n<p>Two</p>")
        val html = NewIssueApi(repo, github.client).render(listOf("One", "Two"))
        assertContains(html.getValue("One"), "<p>One</p>")
        assertContains(html.getValue("Two"), "<p>Two</p>")
        assertEquals(1, github.requests.size)
    }

    @Test
    fun restoresChoicesOnlyIfTheOptionsStillExist() {
        val field = FormElement.Field(
            "os", "OS", "", required = false, FormValue.Choice(emptySet()), FormInput.Dropdown(listOf("Linux", "macOS"), true),
        )
        assertEquals("0,1", FormValue.Choice(setOf(1, 0)).encode())
        assertEquals(FormValue.Choice(setOf(1)), field.decode("1,7"))
        assertNull(field.decode(""))
    }
}
