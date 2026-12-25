package io.github.kuucheen.bettergithub.feature.reposettings.general

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.reposettings.Change
import io.github.kuucheen.bettergithub.feature.reposettings.FakeGitHub
import io.github.kuucheen.bettergithub.feature.reposettings.ModelTest
import io.github.kuucheen.bettergithub.feature.reposettings.json
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class DangerousChangesTest : ModelTest() {
    private val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello" to """{"name":"world-2"}"""))

    // Created when the test runs, because the main thread does not exist before.
    private val model by lazy { GeneralModel(repo, fake.client) }

    private fun body(text: String) = json(text)

    @Test
    fun deletesThisRepository() = runTest(scheduler) {
        model.delete()
        advanceUntilIdle()
        assertEquals(listOf(Change("DELETE", "/repos/octo/hello", null)), fake.changes.toList())
        assertEquals(RepoGone.Deleted, model.gone.value)
    }

    @Test
    fun staysWhenDeletingIsRefused() = runTest(scheduler) {
        fake.changeStatus = HttpStatusCode.Forbidden
        model.delete()
        advanceUntilIdle()
        assertNull(model.gone.value)
    }

    @Test
    fun transfersWithOrWithoutANewName() = runTest(scheduler) {
        model.transfer("mona", null)
        advanceUntilIdle()
        model.transfer("mona", "world")
        advanceUntilIdle()
        assertEquals(
            listOf(
                Change("POST", "/repos/octo/hello/transfer", body("""{"new_owner":"mona"}""")),
                Change("POST", "/repos/octo/hello/transfer", body("""{"new_owner":"mona","new_name":"world"}""")),
            ),
            fake.changes.toList(),
        )
    }

    /** GitHub may change the name that was asked for. */
    @Test
    fun followsARenamedRepository() = runTest(scheduler) {
        model.rename("world")
        advanceUntilIdle()
        assertEquals(Change("PATCH", "/repos/octo/hello", body("""{"name":"world"}""")), fake.changes.single())
        assertEquals(RepoGone.Renamed(RepoId("octo", "world-2")), model.gone.value)
    }
}
