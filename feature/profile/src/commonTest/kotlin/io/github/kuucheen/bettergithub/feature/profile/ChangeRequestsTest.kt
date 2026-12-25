package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.ActionsSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgOptions
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgOptionsModel
import io.github.kuucheen.bettergithub.feature.profile.people.OrgPeopleModel
import io.github.kuucheen.bettergithub.feature.profile.teams.RepoRole
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamInput
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamModel
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** What is sent to GitHub's REST API when something changes, and that the screen returns to the old state if GitHub refuses. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangeRequestsTest {
    private val scheduler = StandardTestDispatcher()
    private val fake = FakeGitHub(
        scheduler,
        mapOf(
            "/orgs/octo" to """{"login":"octo","name":"Octo","description":null,"default_repository_permission":"read","web_commit_signoff_required":false}""",
            "/orgs/octo/actions/permissions" to """{"enabled_repositories":"all","allowed_actions":"all"}""",
            "/orgs/octo/actions/permissions/workflow" to """{"default_workflow_permissions":"read","can_approve_pull_request_reviews":false}""",
            "/users/mona" to """{"id":42}""",
        ),
    )
    private val mona = PersonItem("U_1", UserSummary("mona", "Mona", ""))

    @BeforeTest
    fun setMain() = Dispatchers.setMain(scheduler)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun <T> Loader<T>.loaded(): T = state.first { it is LoadState.Loaded && !it.refreshing }.valueOrNull!!

    @Test
    fun invitesByLoginOrEmail() = runTest(scheduler) {
        val model = OrgPeopleModel("octo", fake.client)
        model.invite("@mona", asOwner = false) {}
        advanceUntilIdle()
        model.invite("mona@example.com", asOwner = true) {}
        advanceUntilIdle()
        assertEquals(
            listOf(
                """POST /orgs/octo/invitations {"invitee_id":42,"role":"direct_member"}""",
                """POST /orgs/octo/invitations {"email":"mona@example.com","role":"admin"}""",
            ),
            fake.changes,
        )
    }

    @Test
    fun changesRolesInTheOrganization() = runTest(scheduler) {
        OrgPeopleModel("octo", fake.client).setOwner(mona, isOwner = true)
        advanceUntilIdle()
        assertEquals(listOf("""PUT /orgs/octo/memberships/mona {"role":"admin"}"""), fake.changes)
    }

    @Test
    fun addsToTeams() = runTest(scheduler) {
        val model = TeamModel("octo", "docs", fake.client)
        model.addMember(" @mona ") {}
        advanceUntilIdle()
        model.addRepository("octo-repo", RepoRole.Write) {}
        model.addRepository("other/repo", RepoRole.Read) {}
        advanceUntilIdle()
        assertContains(fake.changes, """PUT /orgs/octo/teams/docs/memberships/mona {"role":"member"}""")
        assertContains(fake.changes, """PUT /orgs/octo/teams/docs/repos/octo/octo-repo {"permission":"push"}""")
    }

    @Test
    fun describesTeams() {
        assertEquals(
            """{"name":"Docs","description":"","privacy":"closed","notification_setting":"notifications_disabled","parent_team_id":7}""",
            TeamInput(" Docs ", notifies = false).body(parentId = 7).toString(),
        )
    }

    @Test
    fun sendsOnlyChangedOptions() = runTest(scheduler) {
        val model = OrgOptionsModel("octo", fake.client)
        model.options.loaded()
        model.saveTexts(mapOf("description" to " We like fish "))
        advanceUntilIdle()
        assertEquals(listOf("""PATCH /orgs/octo {"description":"We like fish"}"""), fake.changes)
        assertEquals("We like fish", model.options.loaded().text("description"))
    }

    @Test
    fun undoesRefusedOptions() = runTest(scheduler) {
        fake.changeStatus = HttpStatusCode.Forbidden
        val model = OrgOptionsModel("octo", fake.client)
        model.options.loaded()
        model.change(OrgOptions.BASE_PERMISSION, "admin")
        assertEquals("admin", model.options.loaded().text(OrgOptions.BASE_PERMISSION))
        advanceUntilIdle()
        assertEquals("read", model.options.loaded().text(OrgOptions.BASE_PERMISSION))
    }

    @Test
    fun sendsTheSecondChangeAfterTheFirst() = runTest(scheduler) {
        val model = OrgOptionsModel("octo", fake.client)
        model.options.loaded()
        model.change("web_commit_signoff_required", true)
        runCurrent()
        model.change("web_commit_signoff_required", false)
        advanceUntilIdle()
        assertEquals(
            listOf("""PATCH /orgs/octo {"web_commit_signoff_required":true}""", """PATCH /orgs/octo {"web_commit_signoff_required":false}"""),
            fake.changes,
        )
        assertEquals(false, model.options.loaded().isOn("web_commit_signoff_required"))
    }

    @Test
    fun disablingActionsLeavesOutTheRest() = runTest(scheduler) {
        val model = ActionsSettingsModel("octo", fake.client)
        val permissions = model.policy.loaded().permissions
        model.change(permissions.copy(enabledRepositories = ActionsSettingsModel.DISABLED))
        advanceUntilIdle()
        assertEquals(listOf("""PUT /orgs/octo/actions/permissions {"enabled_repositories":"none"}"""), fake.changes)
    }
}
