package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.PropertiesSettings
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import okio.FileSystem
import okio.Path.Companion.toOkioPath

class AccountManagerTest {
    private val settings = PropertiesSettings(Properties())
    private val secrets = InMemorySecureStore()
    private val cache = ResponseCache(FileSystem.SYSTEM, Files.createTempDirectory("accounts-test").toOkioPath(), Dispatchers.Default)

    /** The token is the id of the account it belongs to. */
    private val http = HttpClient(
        MockEngine { request ->
            val id = request.headers["Authorization"]?.removePrefix("Bearer ")
            respond("""{"id": $id, "login": "user$id", "avatar_url": ""}""")
        },
    )

    private fun manager() = AccountManager(settings, secrets, http, cache)

    @Test
    fun accountsSurviveARestart() = runTest {
        val accounts = manager()
        accounts.signIn(GitHubHost.GitHubCom, "1")
        accounts.signIn(GitHubHost.GitHubCom, "2")
        val restarted = manager()
        assertEquals("user2", restarted.state.value.active?.login)
        assertEquals("2", restarted.current().token)
        assertEquals(accounts.state.value, restarted.state.value)
    }

    @Test
    fun anAccountWithoutItsTokenIsSignedOut() = runTest {
        val accounts = manager()
        accounts.signIn(GitHubHost.GitHubCom, "1")
        val second = accounts.signIn(GitHubHost.GitHubCom, "2")
        secrets.remove("token:${second.id}")
        assertEquals("user1", manager().state.value.active?.login)
        secrets.remove("token:1@github.com")
        assertNull(manager().state.value.active)
        assertEquals(AccountsState(), manager().state.value)
    }

    @Test
    fun replacingATokenChangesNothingElse() = runTest {
        val accounts = manager()
        accounts.signIn(GitHubHost.GitHubCom, "1")
        accounts.signIn(GitHubHost.GitHubCom, "2")
        accounts.signIn(GitHubHost.GitHubCom, "1", activate = false)
        assertEquals(listOf("user1", "user2"), accounts.state.value.accounts.map { it.login })
        assertEquals("user2", accounts.state.value.active?.login)
    }

    @Test
    fun signingOutRemovesEverythingOfThatAccountOnly() = runTest {
        val accounts = manager()
        val drafts = DraftStore(settings, accounts)
        val recent = RecentStore(settings, accounts)
        val ids = listOf("1", "21").map { token ->
            val account = accounts.signIn(GitHubHost.GitHubCom, token)
            drafts.set("cli/cli#1", "Draft of $token")
            recent.add(RecentStore.SEARCHES, "Search of $token")
            accounts.clientFor(account).get<JsonElement>("/user")
            account.id
        }
        accounts.signOut(ids.first())
        assertEquals("Draft of 21", drafts.get("cli/cli#1"))
        assertEquals(listOf("Search of 21"), recent.observe(RecentStore.SEARCHES).value)
        assertEquals(emptyList(), settings.keys.filter { ids.first() in it.split(':') })
        assertNull(cache.read(ids.first(), "user?"))

        accounts.signIn(GitHubHost.GitHubCom, "1")
        assertEquals("", drafts.get("cli/cli#1"))
        assertEquals(emptyList(), recent.observe(RecentStore.SEARCHES).value)
    }

    @Test
    fun fileNamesStayInTheirFolder() {
        assertEquals("a b.tar.gz", safeFileName("a b.tar.gz"))
        assertEquals(".._.._etc_passwd", safeFileName("../../etc/passwd"))
        assertEquals("download", safeFileName(".."))
        assertEquals("download", safeFileName(""))
    }
}
