package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import io.github.kuucheen.bettergithub.feature.projects.project.ItemsController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest

/** Changes show at once. If GitHub refuses one, the screen has to go back to what GitHub really has. */
class ItemsControllerTest {
    private val messages = mutableListOf<String>()
    private val project = Project(
        summary = ProjectSummary(
            id = "project",
            number = 1,
            title = "Roadmap",
            description = null,
            owner = ProjectOwner("O_1", "octo-org", isOrg = true),
            isPublic = true,
            isClosed = false,
            isTemplate = false,
            itemCount = 3,
            updatedAt = Instant.fromEpochSeconds(0),
            url = "",
        ),
        readme = "",
        fields = sampleFields,
        views = emptyList(),
        repositories = emptyList(),
        viewer = "mona",
    )

    /** Shows three items, makes [changes] and returns what is on screen once GitHub, which [refuses] some, has answered. */
    private fun test(refuses: (String) -> Boolean, changes: ItemsController.() -> Unit, check: (List<ProjectItem>) -> Unit) = runTest {
        val scope = CoroutineScope(coroutineContext + Job())
        val api = ItemApi(FakeGitHub(refuses = refuses).client)
        val controller = ItemsController(api, { project }, scope, messages::add)
        listOf("a", "b", "c").forEach { controller.show(item(it, status = "todo")) }
        controller.changes()
        scope.coroutineContext.job.children.toList().joinAll()
        check(controller.state.value.items)
        scope.coroutineContext.job.cancel()
    }

    private fun ItemsController.setStatus(id: String, status: String) = setValue(find(id)!!, statusField, FieldValue.Options(status))

    private fun List<ProjectItem>.statusOf(id: String) = first { it.id == id }.valueOf(statusField)

    @Test
    fun keepsTheLastValueGitHubAccepted() = test(
        refuses = { "\"done\"" in it },
        changes = {
            setStatus("a", "doing")
            setStatus("a", "done")
        },
    ) {
        assertEquals(FieldValue.Options("doing"), it.statusOf("a"))
        assertEquals(1, messages.size)
    }

    @Test
    fun aRefusedChangeDoesNotUndoALaterOne() = test(
        refuses = { "\"doing\"" in it },
        changes = {
            setStatus("a", "doing")
            setStatus("a", "done")
        },
    ) { assertEquals(FieldValue.Options("done"), it.statusOf("a")) }

    @Test
    fun putsItemsBackThatCouldNotBeMovedOrRemoved() = test(
        refuses = { true },
        changes = {
            move(find("a")!!, "c")
            delete(find("b")!!)
        },
    ) { items ->
        assertEquals(listOf("a", "b", "c"), items.map { it.id }.sorted())
        assertEquals(2, messages.size)
    }

    @Test
    fun movesAndRemovesRightAway() = test(
        refuses = { false },
        changes = {
            move(find("a")!!, "c")
            delete(find("b")!!)
            assertEquals(listOf("c", "a"), state.value.items.map { it.id })
        },
    ) { items ->
        assertEquals(listOf("c", "a"), items.map { it.id })
        assertTrue(messages.single().startsWith("Removed"))
    }
}
