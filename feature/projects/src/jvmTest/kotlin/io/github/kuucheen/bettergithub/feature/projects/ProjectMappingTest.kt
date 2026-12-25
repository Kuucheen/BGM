package io.github.kuucheen.bettergithub.feature.projects

import androidx.compose.foundation.lazy.items
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.api.toProject
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectDetailsQuery
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking

class ProjectMappingTest {
    private val github = FakeGitHub(ProjectFixture.responses).client

    /** Shows what is wrong with a response instead of only that it can't be read. */
    private fun <T> load(block: suspend () -> T): T = runBlocking {
        try {
            block()
        } catch (e: GitHubException.Unexpected) {
            throw AssertionError(e.cause?.message, e.cause)
        }
    }

    @Test
    fun project() {
        val project = assertNotNull(load { github.query(ProjectDetailsQuery("octo-org", 12)) }.toProject())
        assertEquals("Mobile roadmap", project.summary.title)
        assertEquals(listOf(true, false, false), project.fields.first { it.id == "sprint" }.iterations.map { it.isCompleted })
        assertEquals("status", project.views.first().arrangement.columnsBy)
        assertEquals("sprint:@current", project.views.last().filter)
    }

    @Test
    fun items() {
        val items = load { ItemApi(github).page("P12", null) }.items
        val crash = items.first { it.number == 214 }
        assertEquals(FieldValue.Options("in progress"), crash.values["status"])
        assertEquals(FieldValue.Number(5.0), crash.values["points"])
        assertEquals(listOf("monalisa", "hubot"), crash.assignees.map { it.login })
        assertEquals(SubjectState.IssueClosed, items.first { it.number == 160 }.state)
        assertEquals(ItemKind.Draft, items.last().kind)
    }
}
