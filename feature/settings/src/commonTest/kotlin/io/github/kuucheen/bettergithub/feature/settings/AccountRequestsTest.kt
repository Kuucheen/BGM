package io.github.kuucheen.bettergithub.feature.settings

import app.cash.turbine.test
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.FileSystem

/** What is sent when something changes, and that the screen returns to the old state when GitHub refuses. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountRequestsTest {
    private val scheduler = StandardTestDispatcher()
    private val changes = mutableListOf<String>()
    private var answer = "" to HttpStatusCode.NoContent

    private val lists = mapOf(
        "/user" to """{"login":"mona","avatar_url":"","bio":"Old"}""",
        "/user/emails" to """[{"email":"mona@github.com","primary":true,"verified":true,"visibility":"public"},{"email":"old@github.com"}]""",
        "/user/social_accounts" to """[{"provider":"generic","url":"https://example.com"}]""",
        "/user/keys" to """[{"id":7,"key":"$SSH_KEY","title":"Laptop"}]""",
        "/user/repository_invitations" to """[{"id":3,"repository":{"full_name":"a/b","owner":{"login":"a","avatar_url":""}}}]""",
        "/user/memberships/orgs" to """[{"role":"member","organization":{"login":"octo-org","avatar_url":""}}]""",
    )

    private val github = GitHubClient(
        HttpClient(
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = scheduler
                    addHandler { request ->
                        val path = request.url.encodedPath
                        if (request.method == HttpMethod.Get) return@addHandler respond(lists[path] ?: "[]")
                        changes += listOfNotNull(request.method.value, path, (request.body as? TextContent)?.text).joinToString(" ")
                        respond(answer.first, answer.second)
                    }
                },
            ),
        ),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "settings-test-${Random.nextLong()}", scheduler),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(scheduler)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun <T> Loader<T>.loaded(): T = state.first { it is LoadState.Loaded && !it.refreshing }.valueOrNull!!

    @Test
    fun deletesEmailInTheBody() = runTest(scheduler) {
        val model = EmailsModel(github)
        model.delete(model.emails.loaded().last())
        advanceUntilIdle()
        assertEquals(listOf("""DELETE /user/emails {"emails":["old@github.com"]}"""), changes)
        assertEquals(1, model.emails.loaded().size)
    }

    @Test
    fun nothingIsSkippedWhileAnotherChangeIsOnItsWay() = runTest(scheduler) {
        val emails = EmailsModel(github)
        emails.emails.loaded()
        emails.delete(EmailAddress("a@github.com"))
        emails.delete(EmailAddress("b@github.com"))
        val invitations = InvitationsModel(github)
        val all = invitations.invitations.loaded()
        invitations.decline(all.repositories.single())
        invitations.decline(all.repositories.single().copy(id = 4))
        advanceUntilIdle()
        assertEquals(4, changes.size, "$changes")
    }

    @Test
    fun refreshingKeepsWhatWasTyped() = runTest(scheduler) {
        val model = EditProfileModel(github)
        model.profile.loaded()
        model.edit(model.form.value.copy(bio = "New"))
        model.profile.reload()
        assertEquals("New", model.form.value.bio)
    }

    @Test
    fun undoesWhatGitHubRefused() = runTest(scheduler) {
        answer = """{"message":"No"}""" to HttpStatusCode.UnprocessableEntity
        val model = EmailsModel(github)
        val before = model.emails.loaded()
        model.messages.test {
            model.setPrivate(true)
            assertEquals("private", model.emails.loaded().first().visibility)
            assertEquals("No", awaitItem())
        }
        assertEquals(listOf("""PATCH /user/email/visibility {"visibility":"private"}"""), changes)
        assertEquals(before, model.emails.loaded())
    }

    @Test
    fun removesSocialAccounts() = runTest(scheduler) {
        val model = SocialAccountsModel(github)
        model.remove(model.accounts.loaded().single())
        advanceUntilIdle()
        assertEquals(listOf("""DELETE /user/social_accounts {"account_urls":["https://example.com"]}"""), changes)
    }

    @Test
    fun addsKeysOnlyWhenTheyAreValid() = runTest(scheduler) {
        answer = """{"id":8,"key":"$SSH_KEY","title":"mona@laptop"}""" to HttpStatusCode.Created
        val model = KeysModel(github)
        assertEquals("SHA256:5Sk6p/dK6uYIdb49wxmkLs/ZxYQQeZ594h5NoOL1kYQ", model.keysOf(KeyKind.Authentication).loaded().single().fingerprint)
        model.edit(KeyDraft(KeyKind.Authentication, key = "ssh-ed25519 AAAA"))
        model.add()
        advanceUntilIdle()
        assertEquals(emptyList(), changes)

        model.edit(KeyDraft(KeyKind.Authentication, key = "$SSH_KEY\n"))
        model.add()
        advanceUntilIdle()
        assertEquals(listOf("""POST /user/keys {"title":"mona@laptop","key":"$SSH_KEY"}"""), changes)
        assertEquals(listOf(7L, 8L), model.keysOf(KeyKind.Authentication).loaded().map { it.id })
        assertEquals(null, model.draft.value)
    }

    @Test
    fun answersInvitations() = runTest(scheduler) {
        val model = InvitationsModel(github)
        val invitations = model.invitations.loaded()
        model.accept(invitations.repositories.single())
        model.join(invitations.organizations.single())
        advanceUntilIdle()
        assertEquals(
            setOf("PATCH /user/repository_invitations/3", """PATCH /user/memberships/orgs/octo-org {"state":"active"}"""),
            changes.toSet(),
        )
        assertEquals(Invitations(emptyList(), emptyList()), model.invitations.loaded())
    }
}
